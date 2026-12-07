package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.TransactionDirection
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ParsedRevolutTransaction(
    val amountCents: Long,
    val direction: TransactionDirection,
    val merchant: String,
    val day: LocalDate,
    val timestampMillis: Long,
    val dedupeHash: String,
)

/**
 * Reiner, vom Android-Framework unabhängiger Parser für deutsche und englische
 * Revolut-Benachrichtigungen (`com.revolut.revolut`).
 */
object RevolutNotificationParser {

    private const val DEDUPE_WINDOW_MS = 120_000L

    private val ignoredSubstrings = listOf(
        "bestätigungscode",
        "anmeldecode",
        "einmalcode",
        "sicherheitscode",
        "verification code",
        "passcode",
        "one-time",
        "login code",
        "log in",
        "freigabe",
        "autorisier",
        "authorize",
        "approve",
        "confirm your",
        "bestätige deine",
        "bestätige die",
        "your code",
        "dein code",
        "is your revolut",
        "ist dein revolut",
        "karte gesperrt",
        "karte eingefroren",
        "card frozen",
        "abgelehnt",
        "fehlgeschlagen",
        "storniert",
        "declined",
        "failed",
        "unsuccessful",
        "reversed",
        "cancelled",
        "canceled",
        "insufficient funds",
        "nicht gedeckt",
        "wechselkurs",
        "kursalarm",
        "exchange rate",
        "target rate",
        "invite friends",
        "freunde einladen",
        "cashback-aktion",
        "upgrade to ",
        "upgrade your ",
        "upgrade auf ",
    )

    private val ignoredWordRegex = Regex("""\b(?:otp|2fa)\b""")

    private val incomeSignals = listOf(
        "erhalten",
        "bekommen",
        "eingang",
        "geldeingang",
        "gutschrift",
        "rückerstattung",
        "erstattung",
        "aufgeladen",
        "aufladung",
        "received",
        "refund",
        "top up",
        "topped up",
        "credited",
        "incoming",
        "added money",
    )

    private val expenseSignals = listOf(
        "bezahlt",
        "gezahlt",
        "gesendet",
        "überwiesen",
        "überweisung",
        "abbuchung",
        "kartenzahlung",
        "zahlung",
        "abgehoben",
        "paid",
        "spent",
        "card payment",
        "payment of",
        "payment to",
        "sent",
        "transferred",
        "purchase",
        "withdrew",
    )

    private val genericTitles = setOf(
        "revolut",
        "kartenzahlung",
        "zahlung",
        "überweisung",
        "geldeingang",
        "eingang",
        "rückerstattung",
        "erstattung",
        "aufladung",
        "card payment",
        "payment",
        "transfer",
        "refund",
        "top up",
        "money received",
    )

    // EUR-Betrag mit Symbol vor oder nach der Zahl (kein Leerzeichen zwischen Vorzeichen und Zahl/Symbol):
    // z.B. "−14,50 €", "+45,00 €", "€14.50", "EUR 11.85", "EUR -14.50", "11,85 EUR", "1.234,56 €"
    private val eurAfterNumberRegex = Regex(
        """(?:(?<=^)|(?<=[\s(·:]))([+\-−]?)(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)\s*(?:€|EUR(?![a-zA-Z]))""",
        RegexOption.IGNORE_CASE,
    )
    private val eurBeforeNumberRegex = Regex(
        """(?:(?<=^)|(?<=[\s(·:]))([+\-−]?)(?:€|\bEUR)\s*([+\-−]?)(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )

    private val expenseMerchantRegex = Regex(
        """\b(?:bei|at|an|to)\s+(.+?)(?=\s+(?:bezahlt|gezahlt|gesendet|überwiesen|abgebucht|paid|spent|with|for)\b|\s*[.!?\n(]|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val incomeMerchantRegex = Regex(
        """\b(?:von|from)\s+(.+?)(?=\s+(?:erhalten|bekommen|received|credited|gutgeschrieben)\b|\s*[.!?\n(]|$)""",
        RegexOption.IGNORE_CASE,
    )

    private data class EurMatch(
        val sign: String,
        val cents: Long,
        val rawSpan: String,
    )

    fun parse(
        title: String?,
        text: String?,
        bigText: String? = null,
        subText: String? = null,
        postTimeMillis: Long,
        zoneId: ZoneId = ZoneId.of("Europe/Berlin"),
    ): ParsedRevolutTransaction? {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val cleanBody = (bigText?.trim()?.takeIf { it.isNotEmpty() } ?: text?.trim()?.takeIf { it.isNotEmpty() })
        val cleanSub = subText?.trim()?.takeIf { it.isNotEmpty() }

        val parts = listOfNotNull(cleanTitle, cleanBody, cleanSub).distinct()
        if (parts.isEmpty()) return null
        val combined = parts.joinToString(" · ")
        val lower = combined.lowercase()

        if (ignoredSubstrings.any { it in lower } || ignoredWordRegex.containsMatchIn(lower)) return null

        val eurMatch = extractEurAmount(cleanBody ?: combined)
            ?: extractEurAmount(combined)
            ?: return null

        val hasExplicitIncomeText = incomeSignals.any { it in lower }
        val hasExplicitExpenseText = expenseSignals.any { it in lower }
        val hasPlusSign = eurMatch.sign == "+"
        val hasMinusSign = eurMatch.sign == "-" || eurMatch.sign == "−"
        val hasIncomeSignal = hasExplicitIncomeText || hasPlusSign
        val hasExpenseSignal = hasExplicitExpenseText || hasMinusSign

        // Ohne klares Transaktions- oder Vorzeichen-Signal keine willkürlichen EUR-Texte buchen.
        if (!hasIncomeSignal && !hasExpenseSignal) return null

        val direction = when {
            hasExplicitIncomeText && !hasExplicitExpenseText -> TransactionDirection.INCOME
            hasExplicitExpenseText && !hasExplicitIncomeText -> TransactionDirection.EXPENSE
            hasExplicitIncomeText && hasExplicitExpenseText ->
                if ("rückerstattung" in lower || "refund" in lower || "erhalten" in lower || "received" in lower) {
                    TransactionDirection.INCOME
                } else {
                    TransactionDirection.EXPENSE
                }
            hasPlusSign -> TransactionDirection.INCOME
            else -> TransactionDirection.EXPENSE
        }

        val merchant = extractMerchant(
            title = cleanTitle,
            body = cleanBody,
            direction = direction,
            eurMatch = eurMatch,
        )

        val day = Instant.ofEpochMilli(postTimeMillis).atZone(zoneId).toLocalDate()
        val dedupeHash = computeDedupeHash(
            merchant = merchant,
            amountCents = eurMatch.cents,
            direction = direction,
            timestampMillis = postTimeMillis,
        )

        return ParsedRevolutTransaction(
            amountCents = eurMatch.cents,
            direction = direction,
            merchant = merchant,
            day = day,
            timestampMillis = postTimeMillis,
            dedupeHash = dedupeHash,
        )
    }

    fun computeDedupeHash(
        merchant: String,
        amountCents: Long,
        direction: TransactionDirection,
        timestampMillis: Long,
    ): String {
        val bucket = timestampMillis / DEDUPE_WINDOW_MS
        val normalized = SpendingKern.normalizeMerchantPattern(merchant)
        val payload = "$normalized|$amountCents|${direction.name}|$bucket"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun extractEurAmount(input: String): EurMatch? {
        val matches = buildList {
            eurAfterNumberRegex.findAll(input).forEach { m ->
                parseNumberToCents(m.groupValues[2])?.let { cents ->
                    add(m.range.first to EurMatch(m.groupValues[1], cents, m.value))
                }
            }
            eurBeforeNumberRegex.findAll(input).forEach { m ->
                parseNumberToCents(m.groupValues[3])?.let { cents ->
                    val sign = m.groupValues[1].ifEmpty { m.groupValues[2] }
                    add(m.range.first to EurMatch(sign, cents, m.value))
                }
            }
        }
        return matches.minByOrNull { it.first }?.second
    }

    internal fun parseNumberToCents(rawNumber: String): Long? {
        val t = rawNumber.trim()
        if (t.isEmpty()) return null
        val lastDot = t.lastIndexOf('.')
        val lastComma = t.lastIndexOf(',')

        val (wholeStr, fracStr) = when {
            lastDot >= 0 && lastComma >= 0 -> {
                if (lastComma > lastDot) {
                    // Deutsches Format: 1.234,56
                    val w = t.substring(0, lastComma).replace(".", "")
                    val f = t.substring(lastComma + 1)
                    w to f
                } else {
                    // Englisches Format: 1,234.56
                    val w = t.substring(0, lastDot).replace(",", "")
                    val f = t.substring(lastDot + 1)
                    w to f
                }
            }
            lastComma >= 0 -> {
                val after = t.substring(lastComma + 1)
                if (after.length <= 2 && t.count { it == ',' } == 1) {
                    t.substring(0, lastComma) to after
                } else if (after.length == 3 && t.replace(",", "").all { it.isDigit() }) {
                    t.replace(",", "") to ""
                } else {
                    return null
                }
            }
            lastDot >= 0 -> {
                val after = t.substring(lastDot + 1)
                if (after.length <= 2 && t.count { it == '.' } == 1) {
                    t.substring(0, lastDot) to after
                } else if (after.length == 3 && t.replace(".", "").all { it.isDigit() }) {
                    t.replace(".", "") to ""
                } else {
                    return null
                }
            }
            else -> t to ""
        }

        if (wholeStr.isEmpty() || !wholeStr.all { it.isDigit() } || !fracStr.all { it.isDigit() } || fracStr.length > 2) {
            return null
        }
        val whole = wholeStr.toLongOrNull() ?: return null
        val frac = fracStr.padEnd(2, '0').toLongOrNull() ?: return null
        val cents = runCatching { Math.addExact(Math.multiplyExact(whole, 100L), frac) }.getOrNull() ?: return null
        return cents.takeIf { it in 1L..Validation.MAX_CENTS }
    }

    private fun extractMerchant(
        title: String?,
        body: String?,
        direction: TransactionDirection,
        eurMatch: EurMatch,
    ): String {
        val candidates = listOfNotNull(body, title)
        val pattern = if (direction == TransactionDirection.INCOME) incomeMerchantRegex else expenseMerchantRegex
        for (source in candidates) {
            val match = pattern.find(source)
            val raw = match?.groupValues?.getOrNull(1)?.let(::cleanMerchantCandidate)
            if (!raw.isNullOrEmpty() && !containsCurrencyOnly(raw)) {
                return raw.take(Validation.MAX_NAME_LENGTH)
            }
        }

        // Punkt-getrenntes Kurzformat: "−14,50 € · REWE" oder "REWE · −14,50 €"
        for (source in candidates) {
            if ('·' in source) {
                val segments = source.split('·').map { cleanMerchantCandidate(it) }
                val merchantSegment = segments.firstOrNull { seg ->
                    seg.isNotEmpty() &&
                        extractEurAmount(seg) == null &&
                        seg.lowercase() !in genericTitles &&
                        !containsForeignCurrencyOnly(seg)
                }
                if (merchantSegment != null) {
                    return merchantSegment.take(Validation.MAX_NAME_LENGTH)
                }
            }
        }

        // Titel als Händler, sofern kein generischer Titel und kein reiner Betrag
        if (title != null) {
            val cleanedTitle = cleanMerchantCandidate(title)
            if (
                cleanedTitle.isNotEmpty() &&
                cleanedTitle.lowercase() !in genericTitles &&
                extractEurAmount(cleanedTitle) == null &&
                cleanedTitle != eurMatch.rawSpan
            ) {
                return cleanedTitle.take(Validation.MAX_NAME_LENGTH)
            }
        }

        return if (direction == TransactionDirection.INCOME) "Revolut Eingang" else "Revolut Zahlung"
    }

    private fun cleanMerchantCandidate(raw: String): String =
        raw.trim()
            .trimStart('·', '-', ':', ',', ' ')
            .trimEnd('.', ',', ';', ':', '!', '?', '-', '·', ' ')

    private fun containsCurrencyOnly(raw: String): Boolean =
        extractEurAmount(raw)?.rawSpan == raw.trim()

    private fun containsForeignCurrencyOnly(raw: String): Boolean =
        Regex("""^[+\-−]?\s*[£$¥₣]?\s*\d[\d.,]*\s*(?:GBP|USD|CHF|PLN|SEK|NOK|DKK|CZK|HUF|RON|BGN|JPY|CAD|AUD|[£$])?\s*$""", RegexOption.IGNORE_CASE)
            .matches(raw.trim())
}
