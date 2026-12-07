package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionStatus
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

enum class CsvBankFormat {
    REVOLUT,
    DKB_GIRO,
    DKB_CARD,
    UNKNOWN,
}

enum class CsvDuplicateReason {
    EXACT_HASH,
    SOFT_MATCH,
}

data class CsvImportCandidate(
    val rowIndex: Int,
    val day: LocalDate,
    val amountCents: Long,
    val direction: TransactionDirection,
    val merchant: String,
    val suggestedCategory: String,
    val note: String?,
    val dedupeHash: String,
    val timestampMillis: Long,
    val duplicateReason: CsvDuplicateReason?,
) {
    val isDuplicate: Boolean get() = duplicateReason != null
}

data class CsvParseResult(
    val format: CsvBankFormat,
    val candidates: List<CsvImportCandidate>,
    val skippedStatusCount: Int = 0,
    val skippedNonEurCount: Int = 0,
    val skippedInvalidCount: Int = 0,
) {
    val recognized: Boolean get() = format != CsvBankFormat.UNKNOWN
    val newCount: Int get() = candidates.count { !it.isDuplicate }
    val duplicateCount: Int get() = candidates.count { it.isDuplicate }
}

/**
 * Reiner Kotlin-CSV-Parser für Revolut (DE & EN) und DKB (Girokonto alt/neu & Kreditkarte).
 * Alle Beträge strikt als ganzzahlige `Long`-Cent, ohne `Float` oder `Double`.
 */
object CsvTransactionParser {

    private val windows1252: Charset = Charset.forName("windows-1252")
    private val whitespaceRegex = Regex("""\s+""")
    private val tokenSplitRegex = Regex("""[^a-z0-9äöüß]+""")

    private val dateTimeSpaceFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val dateTimeSpaceShortFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val dateTimeIsoFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME
    private val dateDe4Formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val dateDe2Formatter = DateTimeFormatterBuilder()
        .appendPattern("dd.MM.")
        .appendValueReduced(ChronoField.YEAR, 2, 2, 2000)
        .toFormatter()
    private val dateIsoFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    private val ignoredStates = setOf(
        "reverted",
        "failed",
        "declined",
        "pending",
        "cancelled",
        "canceled",
        "rückgängig gemacht",
        "rueckgaengig gemacht",
        "fehlgeschlagen",
        "abgelehnt",
        "ausstehend",
        "storniert",
        "vorgemerkt",
        "nein",
        "no",
    )

    private val merchantStopwords = setOf(
        "gmbh",
        "mbh",
        "kg",
        "ohg",
        "ag",
        "se",
        "ug",
        "co",
        "und",
        "der",
        "die",
        "das",
        "von",
        "bei",
        "fuer",
        "für",
        "markt",
        "filiale",
        "sagt",
        "danke",
        "deutschland",
        "germany",
        "berlin",
        "hamburg",
        "muenchen",
        "münchen",
        "card",
        "payment",
        "revolut",
        "zahlung",
        "kartenzahlung",
        "lastschrift",
        "ueberweisung",
        "überweisung",
        "eingang",
        "ausgabe",
    )

    fun decodeBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val hasUtf8Bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        val offset = if (hasUtf8Bom) 3 else 0
        val length = bytes.size - offset
        val utf8Decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return runCatching {
            utf8Decoder.decode(ByteBuffer.wrap(bytes, offset, length)).toString()
        }.getOrElse {
            String(bytes, offset, length, windows1252)
        }
    }

    fun parseBytes(
        bytes: ByteArray,
        existingTransactions: List<SpendingKern.TransactionInput> = emptyList(),
        merchantRules: List<SpendingKern.MerchantRuleInput> = emptyList(),
        zoneId: ZoneId = ZoneId.of("Europe/Berlin"),
    ): CsvParseResult = parseText(
        text = decodeBytes(bytes),
        existingTransactions = existingTransactions,
        merchantRules = merchantRules,
        zoneId = zoneId,
    )

    fun parseText(
        text: String,
        existingTransactions: List<SpendingKern.TransactionInput> = emptyList(),
        merchantRules: List<SpendingKern.MerchantRuleInput> = emptyList(),
        zoneId: ZoneId = ZoneId.of("Europe/Berlin"),
    ): CsvParseResult {
        val cleaned = text.removePrefix("\uFEFF")
        if (cleaned.isBlank()) {
            return CsvParseResult(format = CsvBankFormat.UNKNOWN, candidates = emptyList())
        }

        val detected = detectHeader(cleaned)
            ?: return CsvParseResult(format = CsvBankFormat.UNKNOWN, candidates = emptyList())

        return when (detected.format) {
            CsvBankFormat.REVOLUT -> parseRevolut(
                rows = detected.rows,
                headerIndex = detected.headerIndex,
                headers = detected.headers,
                existingTransactions = existingTransactions,
                merchantRules = merchantRules,
                zoneId = zoneId,
            )
            CsvBankFormat.DKB_GIRO -> parseDkbGiro(
                rows = detected.rows,
                headerIndex = detected.headerIndex,
                headers = detected.headers,
                existingTransactions = existingTransactions,
                merchantRules = merchantRules,
                zoneId = zoneId,
            )
            CsvBankFormat.DKB_CARD -> parseDkbCard(
                rows = detected.rows,
                headerIndex = detected.headerIndex,
                headers = detected.headers,
                existingTransactions = existingTransactions,
                merchantRules = merchantRules,
                zoneId = zoneId,
            )
            CsvBankFormat.UNKNOWN -> CsvParseResult(format = CsvBankFormat.UNKNOWN, candidates = emptyList())
        }
    }

    private data class DetectedHeader(
        val format: CsvBankFormat,
        val delimiter: Char,
        val rows: List<List<String>>,
        val headerIndex: Int,
        val headers: Map<String, Int>,
    )

    private fun detectHeader(text: String): DetectedHeader? {
        for (delimiter in listOf(';', ',')) {
            val rows = parseCsvRows(text, delimiter)
            val limit = minOf(rows.size, 40)
            for (idx in 0 until limit) {
                val row = rows[idx]
                if (row.size < 4) continue
                val map = buildHeaderMap(row)
                val format = classifyHeaders(map)
                if (format != CsvBankFormat.UNKNOWN) {
                    return DetectedHeader(
                        format = format,
                        delimiter = delimiter,
                        rows = rows,
                        headerIndex = idx,
                        headers = map,
                    )
                }
            }
        }
        return null
    }

    private fun buildHeaderMap(row: List<String>): Map<String, Int> {
        val result = linkedMapOf<String, Int>()
        row.forEachIndexed { idx, raw ->
            val key = normalizeHeader(raw)
            if (key.isNotEmpty() && key !in result) {
                result[key] = idx
            }
        }
        return result
    }

    private fun normalizeHeader(raw: String): String =
        raw.removePrefix("\uFEFF")
            .trim()
            .replace(whitespaceRegex, " ")
            .lowercase(Locale.GERMAN)

    private fun classifyHeaders(headers: Map<String, Int>): CsvBankFormat {
        val keys = headers.keys

        // Revolut DE & EN
        val hasRevDesc = "description" in keys || "beschreibung" in keys
        val hasRevAmount = "amount" in keys || "betrag" in keys
        val hasRevCurrency = "currency" in keys || "währung" in keys || "waehrung" in keys
        val hasRevDate = "started date" in keys ||
            "completed date" in keys ||
            "datum" in keys ||
            "startdatum" in keys ||
            "abgeschlossen am" in keys ||
            "abschlussdatum" in keys
        val hasRevType = "type" in keys || "art" in keys || "product" in keys || "produkt" in keys
        if (hasRevDesc && hasRevAmount && hasRevCurrency && hasRevDate && hasRevType) {
            return CsvBankFormat.REVOLUT
        }

        // DKB Kreditkarte
        val hasDkbCardDate = "belegdatum" in keys || ("umsatz abgerechnet" in keys && "wertstellung" in keys)
        val hasDkbCardDesc = "beschreibung" in keys
        val hasDkbAmount = keys.any { it == "betrag (eur)" || it == "betrag (€)" || it == "betrag" }
        if (hasDkbCardDate && hasDkbCardDesc && hasDkbAmount) {
            return CsvBankFormat.DKB_CARD
        }

        // DKB Girokonto (alt & neu)
        val hasDkbGiroDate = "buchungstag" in keys || "buchungsdatum" in keys
        val hasDkbGiroParty = keys.any {
            it.contains("auftraggeber") ||
                it.contains("begünstigter") ||
                it.contains("zahlungsempfänger") ||
                it.contains("zahlungspflichtige") ||
                it == "verwendungszweck"
        }
        if (hasDkbGiroDate && hasDkbAmount && hasDkbGiroParty) {
            return CsvBankFormat.DKB_GIRO
        }

        return CsvBankFormat.UNKNOWN
    }

    private fun parseRevolut(
        rows: List<List<String>>,
        headerIndex: Int,
        headers: Map<String, Int>,
        existingTransactions: List<SpendingKern.TransactionInput>,
        merchantRules: List<SpendingKern.MerchantRuleInput>,
        zoneId: ZoneId,
    ): CsvParseResult {
        val completedIdx = findColumn(headers, "completed date", "abgeschlossen am", "abschlussdatum")
        val startedIdx = findColumn(headers, "started date", "startdatum", "datum")
        val descIdx = findColumn(headers, "description", "beschreibung")
        val amountIdx = findColumn(headers, "amount", "betrag")
        val feeIdx = findColumn(headers, "fee", "gebühr", "gebuehr")
        val currencyIdx = findColumn(headers, "currency", "währung", "waehrung")
        val stateIdx = findColumn(headers, "state", "status")
        val typeIdx = findColumn(headers, "type", "art")

        val existingHashes = existingTransactions.map { it.dedupeHash }.toSet()
        val activeExisting = existingTransactions.filter { it.status != TransactionStatus.DISMISSED }
        val occurrenceCounter = mutableMapOf<String, Int>()
        val candidates = mutableListOf<CsvImportCandidate>()
        var skippedStatus = 0
        var skippedNonEur = 0
        var skippedInvalid = 0

        for (r in (headerIndex + 1) until rows.size) {
            val row = rows[r]
            if (row.all { it.isBlank() }) continue

            val stateRaw = stateIdx?.let { row.getOrNull(it)?.trim()?.lowercase(Locale.GERMAN) }.orEmpty()
            if (stateRaw.isNotEmpty() && stateRaw in ignoredStates) {
                skippedStatus++
                continue
            }

            val currency = currencyIdx?.let { row.getOrNull(it)?.trim()?.uppercase(Locale.ROOT) }.orEmpty()
            if (currency.isNotEmpty() && currency != "EUR" && currency != "€") {
                skippedNonEur++
                continue
            }

            val dateStr = completedIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: startedIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            val parsedDate = dateStr?.let { parseDate(it, zoneId) }
            if (parsedDate == null) {
                skippedInvalid++
                continue
            }

            val rawAmount = amountIdx?.let { row.getOrNull(it)?.let(::parseSignedCents) }
            if (rawAmount == null || rawAmount == 0L) {
                skippedInvalid++
                continue
            }
            val rawFee = feeIdx?.let { row.getOrNull(it)?.takeIf { s -> s.isNotBlank() }?.let(::parseSignedCents) } ?: 0L
            val absFee = abs(rawFee)

            val (direction, finalCents) = if (rawAmount < 0L) {
                val totalExpense = runCatching { Math.addExact(abs(rawAmount), absFee) }.getOrNull()
                if (totalExpense == null || totalExpense !in 1L..Validation.MAX_CENTS) {
                    skippedInvalid++
                    continue
                }
                TransactionDirection.EXPENSE to totalExpense
            } else {
                val netIncome = rawAmount - absFee
                when {
                    netIncome > 0L -> TransactionDirection.INCOME to netIncome
                    netIncome < 0L -> TransactionDirection.EXPENSE to -netIncome
                    else -> {
                        skippedInvalid++
                        continue
                    }
                }
            }

            val rawMerchant = descIdx?.let { row.getOrNull(it)?.trim() }.orEmpty()
                .ifEmpty { if (direction == TransactionDirection.INCOME) "Revolut Eingang" else "Revolut Zahlung" }
            val merchant = cleanText(rawMerchant, Validation.MAX_NAME_LENGTH)
            val noteRaw = typeIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            val note = noteRaw?.let { cleanText(it, Validation.MAX_NOTE_LENGTH) }

            candidates += buildCandidate(
                format = CsvBankFormat.REVOLUT,
                rowIndex = r,
                day = parsedDate.first,
                timestampMillis = parsedDate.second,
                amountCents = finalCents,
                direction = direction,
                merchant = merchant,
                note = note,
                existingHashes = existingHashes,
                activeExisting = activeExisting,
                merchantRules = merchantRules,
                occurrenceCounter = occurrenceCounter,
            )
        }

        return CsvParseResult(
            format = CsvBankFormat.REVOLUT,
            candidates = candidates,
            skippedStatusCount = skippedStatus,
            skippedNonEurCount = skippedNonEur,
            skippedInvalidCount = skippedInvalid,
        )
    }

    private fun parseDkbGiro(
        rows: List<List<String>>,
        headerIndex: Int,
        headers: Map<String, Int>,
        existingTransactions: List<SpendingKern.TransactionInput>,
        merchantRules: List<SpendingKern.MerchantRuleInput>,
        zoneId: ZoneId,
    ): CsvParseResult {
        val bookingDateIdx = findColumn(headers, "buchungstag", "buchungsdatum")
        val valueDateIdx = findColumn(headers, "wertstellung", "wertstellungsdatum")
        val statusIdx = findColumn(headers, "status")
        val classicPartyIdx = findColumnMatching(headers) { it.contains("auftraggeber") || it.contains("begünstigter") }
        val payerIdx = findColumnMatching(headers) { it.contains("zahlungspflichtige") }
        val payeeIdx = findColumnMatching(headers) { it.contains("zahlungsempfänger") }
        val purposeIdx = findColumn(headers, "verwendungszweck")
        val bookingTextIdx = findColumn(headers, "buchungstext", "umsatztyp")
        val amountIdx = findColumn(headers, "betrag (eur)", "betrag (€)", "betrag")

        val existingHashes = existingTransactions.map { it.dedupeHash }.toSet()
        val activeExisting = existingTransactions.filter { it.status != TransactionStatus.DISMISSED }
        val occurrenceCounter = mutableMapOf<String, Int>()
        val candidates = mutableListOf<CsvImportCandidate>()
        var skippedStatus = 0
        var skippedInvalid = 0

        for (r in (headerIndex + 1) until rows.size) {
            val row = rows[r]
            if (row.all { it.isBlank() }) continue

            val statusRaw = statusIdx?.let { row.getOrNull(it)?.trim()?.lowercase(Locale.GERMAN) }.orEmpty()
            if (statusRaw.isNotEmpty() && statusRaw in ignoredStates) {
                skippedStatus++
                continue
            }

            val dateStr = bookingDateIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: valueDateIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            val parsedDate = dateStr?.let { parseDate(it, zoneId) }
            if (parsedDate == null) {
                skippedInvalid++
                continue
            }

            val rawAmount = amountIdx?.let { row.getOrNull(it)?.let(::parseSignedCents) }
            if (rawAmount == null || rawAmount == 0L) {
                skippedInvalid++
                continue
            }

            val direction = if (rawAmount < 0L) TransactionDirection.EXPENSE else TransactionDirection.INCOME
            val absCents = abs(rawAmount)
            if (absCents !in 1L..Validation.MAX_CENTS) {
                skippedInvalid++
                continue
            }

            val purpose = purposeIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            val bookingText = bookingTextIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            val classicParty = classicPartyIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            val payer = payerIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            val payee = payeeIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }

            val rawMerchant = when {
                classicParty != null -> classicParty
                direction == TransactionDirection.EXPENSE -> payee ?: payer ?: purpose ?: bookingText ?: "DKB Ausgabe"
                else -> payer ?: payee ?: purpose ?: bookingText ?: "DKB Eingang"
            }
            val merchant = cleanText(rawMerchant, Validation.MAX_NAME_LENGTH)
            val note = purpose?.takeIf { !it.equals(rawMerchant, ignoreCase = true) }
                ?.let { cleanText(it, Validation.MAX_NOTE_LENGTH) }

            candidates += buildCandidate(
                format = CsvBankFormat.DKB_GIRO,
                rowIndex = r,
                day = parsedDate.first,
                timestampMillis = parsedDate.second,
                amountCents = absCents,
                direction = direction,
                merchant = merchant,
                note = note,
                existingHashes = existingHashes,
                activeExisting = activeExisting,
                merchantRules = merchantRules,
                occurrenceCounter = occurrenceCounter,
            )
        }

        return CsvParseResult(
            format = CsvBankFormat.DKB_GIRO,
            candidates = candidates,
            skippedStatusCount = skippedStatus,
            skippedInvalidCount = skippedInvalid,
        )
    }

    private fun parseDkbCard(
        rows: List<List<String>>,
        headerIndex: Int,
        headers: Map<String, Int>,
        existingTransactions: List<SpendingKern.TransactionInput>,
        merchantRules: List<SpendingKern.MerchantRuleInput>,
        zoneId: ZoneId,
    ): CsvParseResult {
        val settledIdx = findColumn(headers, "umsatz abgerechnet", "status")
        val receiptDateIdx = findColumn(headers, "belegdatum")
        val valueDateIdx = findColumn(headers, "wertstellung", "wertstellungsdatum")
        val descIdx = findColumn(headers, "beschreibung")
        val amountIdx = findColumn(headers, "betrag (eur)", "betrag (€)", "betrag")
        val origAmountIdx = findColumn(headers, "ursprünglicher betrag", "urspruenglicher betrag")

        val existingHashes = existingTransactions.map { it.dedupeHash }.toSet()
        val activeExisting = existingTransactions.filter { it.status != TransactionStatus.DISMISSED }
        val occurrenceCounter = mutableMapOf<String, Int>()
        val candidates = mutableListOf<CsvImportCandidate>()
        var skippedStatus = 0
        var skippedInvalid = 0

        for (r in (headerIndex + 1) until rows.size) {
            val row = rows[r]
            if (row.all { it.isBlank() }) continue

            val settledRaw = settledIdx?.let { row.getOrNull(it)?.trim()?.lowercase(Locale.GERMAN) }.orEmpty()
            if (settledRaw.isNotEmpty() && settledRaw in ignoredStates) {
                skippedStatus++
                continue
            }

            val dateStr = receiptDateIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: valueDateIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            val parsedDate = dateStr?.let { parseDate(it, zoneId) }
            if (parsedDate == null) {
                skippedInvalid++
                continue
            }

            val rawAmount = amountIdx?.let { row.getOrNull(it)?.let(::parseSignedCents) }
            if (rawAmount == null || rawAmount == 0L) {
                skippedInvalid++
                continue
            }

            val direction = if (rawAmount < 0L) TransactionDirection.EXPENSE else TransactionDirection.INCOME
            val absCents = abs(rawAmount)
            if (absCents !in 1L..Validation.MAX_CENTS) {
                skippedInvalid++
                continue
            }

            val rawMerchant = descIdx?.let { row.getOrNull(it)?.trim() }.orEmpty()
                .ifEmpty { if (direction == TransactionDirection.INCOME) "DKB Karte Eingang" else "DKB Kartenzahlung" }
            val merchant = cleanText(rawMerchant, Validation.MAX_NAME_LENGTH)
            val note = origAmountIdx?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?.let { cleanText(it, Validation.MAX_NOTE_LENGTH) }

            candidates += buildCandidate(
                format = CsvBankFormat.DKB_CARD,
                rowIndex = r,
                day = parsedDate.first,
                timestampMillis = parsedDate.second,
                amountCents = absCents,
                direction = direction,
                merchant = merchant,
                note = note,
                existingHashes = existingHashes,
                activeExisting = activeExisting,
                merchantRules = merchantRules,
                occurrenceCounter = occurrenceCounter,
            )
        }

        return CsvParseResult(
            format = CsvBankFormat.DKB_CARD,
            candidates = candidates,
            skippedStatusCount = skippedStatus,
            skippedInvalidCount = skippedInvalid,
        )
    }

    private fun buildCandidate(
        format: CsvBankFormat,
        rowIndex: Int,
        day: LocalDate,
        timestampMillis: Long,
        amountCents: Long,
        direction: TransactionDirection,
        merchant: String,
        note: String?,
        existingHashes: Set<String>,
        activeExisting: List<SpendingKern.TransactionInput>,
        merchantRules: List<SpendingKern.MerchantRuleInput>,
        occurrenceCounter: MutableMap<String, Int>,
    ): CsvImportCandidate {
        val normalized = SpendingKern.normalizeMerchantPattern(merchant)
        val occKey = "${format.name}|$day|${direction.name}|$amountCents|$normalized"
        val occIndex = occurrenceCounter[occKey] ?: 0
        occurrenceCounter[occKey] = occIndex + 1

        val dedupeHash = computeCsvDedupeHash(
            format = format,
            day = day,
            direction = direction,
            amountCents = amountCents,
            merchant = merchant,
            occurrenceIndex = occIndex,
        )

        val duplicateReason = when {
            dedupeHash in existingHashes -> CsvDuplicateReason.EXACT_HASH
            isSoftDuplicate(day, amountCents, direction, merchant, activeExisting) -> CsvDuplicateReason.SOFT_MATCH
            else -> null
        }

        val suggestedCategory = SpendingKern.suggestCategoryForNotification(
            merchant = merchant,
            direction = direction,
            rules = merchantRules,
        )

        return CsvImportCandidate(
            rowIndex = rowIndex,
            day = day,
            amountCents = amountCents,
            direction = direction,
            merchant = merchant,
            suggestedCategory = suggestedCategory,
            note = note,
            dedupeHash = dedupeHash,
            timestampMillis = timestampMillis,
            duplicateReason = duplicateReason,
        )
    }

    fun computeCsvDedupeHash(
        format: CsvBankFormat,
        day: LocalDate,
        direction: TransactionDirection,
        amountCents: Long,
        merchant: String,
        occurrenceIndex: Int = 0,
    ): String {
        val normalized = SpendingKern.normalizeMerchantPattern(merchant)
        val payload = "csv|${format.name}|$day|${direction.name}|$amountCents|$normalized|$occurrenceIndex"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(StandardCharsets.UTF_8))
        return "csv:" + digest.joinToString("") { "%02x".format(it) }
    }

    fun isSoftDuplicate(
        day: LocalDate,
        amountCents: Long,
        direction: TransactionDirection,
        merchant: String,
        existingTransactions: List<SpendingKern.TransactionInput>,
    ): Boolean = existingTransactions.any { existing ->
        existing.status != TransactionStatus.DISMISSED &&
            existing.amountCents == amountCents &&
            existing.direction == direction &&
            abs(ChronoUnit.DAYS.between(existing.day, day)) <= 1L &&
            merchantsSoftMatch(existing.merchant, merchant)
    }

    internal fun merchantsSoftMatch(left: String, right: String): Boolean {
        val a = SpendingKern.normalizeMerchantPattern(left)
        val b = SpendingKern.normalizeMerchantPattern(right)
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        if ((a.length >= 3 && b.contains(a)) || (b.length >= 3 && a.contains(b))) return true

        val tokensA = significantTokens(a)
        val tokensB = significantTokens(b)
        if (tokensA.isEmpty() || tokensB.isEmpty()) return false
        return tokensA.any { it in tokensB }
    }

    private fun significantTokens(normalized: String): Set<String> =
        normalized.split(tokenSplitRegex)
            .filter { it.length >= 3 && it !in merchantStopwords && !it.all(Char::isDigit) }
            .toSet()

    internal fun parseSignedCents(raw: String): Long? {
        var t = raw.trim()
            .replace("\u00A0", "")
            .replace(" ", "")
            .replace("EUR", "", ignoreCase = true)
            .replace("€", "")
            .trim()
        if (t.isEmpty()) return null

        var negative = false
        when {
            t.startsWith("-") || t.startsWith("−") || t.startsWith("–") -> {
                negative = true
                t = t.substring(1)
            }
            t.startsWith("+") -> t = t.substring(1)
            t.endsWith("-") || t.endsWith("−") -> {
                negative = true
                t = t.dropLast(1)
            }
        }
        if (t.isEmpty()) return null

        val lastDot = t.lastIndexOf('.')
        val lastComma = t.lastIndexOf(',')
        val (wholeStr, fracStr) = when {
            lastDot >= 0 && lastComma >= 0 -> {
                if (lastComma > lastDot) {
                    t.substring(0, lastComma).replace(".", "") to t.substring(lastComma + 1)
                } else {
                    t.substring(0, lastDot).replace(",", "") to t.substring(lastDot + 1)
                }
            }
            lastComma >= 0 -> {
                val after = t.substring(lastComma + 1)
                if (after.length <= 2 && t.count { it == ',' } == 1) {
                    t.substring(0, lastComma) to after
                } else if (after.length == 3 && t.replace(",", "").all(Char::isDigit)) {
                    t.replace(",", "") to ""
                } else {
                    return null
                }
            }
            lastDot >= 0 -> {
                val after = t.substring(lastDot + 1)
                if (after.length <= 2 && t.count { it == '.' } == 1) {
                    t.substring(0, lastDot) to after
                } else if (after.length == 3 && t.replace(".", "").all(Char::isDigit)) {
                    t.replace(".", "") to ""
                } else {
                    return null
                }
            }
            else -> t to ""
        }

        if (wholeStr.isEmpty() || !wholeStr.all(Char::isDigit) || !fracStr.all(Char::isDigit) || fracStr.length > 2) {
            return null
        }
        val whole = wholeStr.toLongOrNull() ?: return null
        val frac = fracStr.padEnd(2, '0').toLongOrNull() ?: return null
        val absCents = runCatching { Math.addExact(Math.multiplyExact(whole, 100L), frac) }.getOrNull() ?: return null
        if (absCents > Validation.MAX_CENTS) return null
        return if (negative) -absCents else absCents
    }

    private fun parseDate(raw: String, zoneId: ZoneId): Pair<LocalDate, Long>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        for (fmt in listOf(dateTimeSpaceFormatter, dateTimeSpaceShortFormatter, dateTimeIsoFormatter)) {
            val ldt = runCatching { LocalDateTime.parse(trimmed, fmt) }.getOrNull()
            if (ldt != null) {
                return ldt.toLocalDate() to ldt.atZone(zoneId).toInstant().toEpochMilli()
            }
        }

        val day = runCatching { LocalDate.parse(trimmed, dateIsoFormatter) }.getOrNull()
            ?: runCatching { LocalDate.parse(trimmed, dateDe4Formatter) }.getOrNull()
            ?: runCatching { LocalDate.parse(trimmed, dateDe2Formatter) }.getOrNull()
            ?: return null

        val ts = day.atTime(12, 0).atZone(zoneId).toInstant().toEpochMilli()
        return day to ts
    }

    private fun findColumn(headers: Map<String, Int>, vararg names: String): Int? =
        names.firstNotNullOfOrNull { headers[it] }

    private fun findColumnMatching(headers: Map<String, Int>, predicate: (String) -> Boolean): Int? =
        headers.entries.firstOrNull { predicate(it.key) }?.value

    private fun cleanText(raw: String, maxLength: Int): String =
        raw.replace('\r', ' ')
            .replace('\n', ' ')
            .replace(whitespaceRegex, " ")
            .trim()
            .take(maxLength)

    /**
     * RFC-4180 CSV-Parser mit Unterstützung für Anführungszeichen, doppelte Quotes (`""`)
     * und Zeilenumbrüche innerhalb zitierter Felder.
     */
    internal fun parseCsvRows(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = text.length

        while (i < len) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                    } else {
                        inQuotes = false
                        i++
                    }
                } else {
                    field.append(ch)
                    i++
                }
            } else {
                when (ch) {
                    '"' -> {
                        if (field.isEmpty()) {
                            inQuotes = true
                        } else {
                            field.append(ch)
                        }
                        i++
                    }
                    delimiter -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        i++
                    }
                    '\r' -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        rows += currentRow.toList()
                        currentRow.clear()
                        i += if (i + 1 < len && text[i + 1] == '\n') 2 else 1
                    }
                    '\n' -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        rows += currentRow.toList()
                        currentRow.clear()
                        i++
                    }
                    else -> {
                        field.append(ch)
                        i++
                    }
                }
            }
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow += field.toString()
            rows += currentRow.toList()
        }
        return rows
    }
}
