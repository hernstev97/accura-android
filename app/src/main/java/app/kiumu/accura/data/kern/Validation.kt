package app.kiumu.accura.data.kern

import app.kiumu.accura.data.EditErrorCode
import app.kiumu.accura.data.EditResult
import java.time.ZoneId

/**
 * Eingabeprüfungen analog zu `convex/editing.ts`: Längen, Steuerzeichen, Betragsgrenzen,
 * Kündigungsfristen und Kreditdaten.
 */
object Validation {
    const val MAX_NAME_LENGTH = 80
    const val MAX_CATEGORY_LENGTH = 40
    const val MAX_NOTE_LENGTH = 1_000
    const val MAX_CENTS = 100_000_000_00L // 1 Mrd. €
    const val MAX_ORDER = 1_000_000
    const val MAX_KCAL = 20_000

    private fun hasDisallowedControlChars(text: String, allowNewlines: Boolean): Boolean =
        text.any { ch ->
            ch.code < 0x20 && !(allowNewlines && (ch == '\n' || ch == '\r' || ch == '\t'))
        }

    fun requiredText(raw: String, field: String, maxLen: Int): Result<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return Result.failure(ValidationException(field, "Bitte gib einen Text ein."))
        if (trimmed.length > maxLen) return Result.failure(ValidationException(field, "Höchstens $maxLen Zeichen erlaubt."))
        if (hasDisallowedControlChars(trimmed, allowNewlines = false)) {
            return Result.failure(ValidationException(field, "Ungültige Steuerzeichen im Text."))
        }
        return Result.success(trimmed)
    }

    fun optionalText(raw: String?, field: String, maxLen: Int, allowNewlines: Boolean = false): Result<String?> {
        if (raw == null) return Result.success(null)
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return Result.success(null)
        if (trimmed.length > maxLen) return Result.failure(ValidationException(field, "Höchstens $maxLen Zeichen erlaubt."))
        if (hasDisallowedControlChars(trimmed, allowNewlines = allowNewlines)) {
            return Result.failure(ValidationException(field, "Ungültige Steuerzeichen im Text."))
        }
        return Result.success(trimmed)
    }

    fun nonNegativeCents(value: Long, field: String): Result<Long> {
        if (value < 0L || value > MAX_CENTS) {
            return Result.failure(ValidationException(field, "Betrag muss zwischen 0 € und 1 Mrd. € liegen."))
        }
        return Result.success(value)
    }

    fun positiveCents(value: Long, field: String): Result<Long> {
        if (value <= 0L || value > MAX_CENTS) {
            return Result.failure(ValidationException(field, "Betrag muss größer als 0 € sein."))
        }
        return Result.success(value)
    }

    fun signedCents(value: Long, field: String): Result<Long> {
        if (value < -MAX_CENTS || value > MAX_CENTS) {
            return Result.failure(ValidationException(field, "Betrag überschreitet die zulässige Grenze."))
        }
        return Result.success(value)
    }

    fun dayOfMonth(value: Int?, field: String): Result<Int?> {
        if (value == null) return Result.success(null)
        if (value !in 1..31) {
            return Result.failure(ValidationException(field, "Tag des Monats muss zwischen 1 und 31 liegen."))
        }
        return Result.success(value)
    }

    fun orderValue(value: Int, field: String = "order"): Result<Int> {
        if (value !in 0..MAX_ORDER) {
            return Result.failure(ValidationException(field, "Reihenfolge muss zwischen 0 und $MAX_ORDER liegen."))
        }
        return Result.success(value)
    }

    fun timeZone(zone: String): Result<String> {
        val trimmed = zone.trim()
        if (trimmed.isEmpty() || trimmed.length > 64 || runCatching { ZoneId.of(trimmed) }.isFailure) {
            return Result.failure(ValidationException("homeTimeZone", "Ungültige Zeitzone."))
        }
        return Result.success(trimmed)
    }

    fun validateNotice(
        contractEndDay: String?,
        noticePeriodDays: Int?,
        noticePeriodMonths: Int?,
    ): Result<Triple<String?, Int?, Int?>> {
        val end = contractEndDay?.trim()?.takeIf { it.isNotEmpty() }
        if (end != null && CalendarKern.parseStrictDay(end) == null) {
            return Result.failure(ValidationException("contractEndDay", "Das Vertragsende braucht das Format JJJJ-MM-TT."))
        }
        if (noticePeriodDays != null && noticePeriodMonths != null) {
            return Result.failure(ValidationException("noticePeriodDays", "Kündigungsfrist nur in Tagen oder in Monaten angeben."))
        }
        if (noticePeriodDays != null && noticePeriodDays !in 0..NoticeKern.MAX_NOTICE_PERIOD_DAYS) {
            return Result.failure(ValidationException("noticePeriodDays", "Kündigungsfrist in Tagen muss zwischen 0 und ${NoticeKern.MAX_NOTICE_PERIOD_DAYS} liegen."))
        }
        if (noticePeriodMonths != null && noticePeriodMonths !in 0..NoticeKern.MAX_NOTICE_PERIOD_MONTHS) {
            return Result.failure(ValidationException("noticePeriodMonths", "Kündigungsfrist in Monaten muss zwischen 0 und ${NoticeKern.MAX_NOTICE_PERIOD_MONTHS} liegen."))
        }
        return Result.success(Triple(end, noticePeriodDays, noticePeriodMonths))
    }

    class ValidationException(val field: String, override val message: String) : IllegalArgumentException(message)

    fun ValidationException.toFailure(): EditResult.Failure =
        EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, field = field, message = message)
}
