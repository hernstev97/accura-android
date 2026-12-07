package app.kiumu.accura.data.kern

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Kalenderrechnung ohne Uhr und ohne lokale Zeitzone auf Basis von [LocalDate] und [YearMonth].
 */
object CalendarKern {

    fun isDayOfMonth(dayOfMonth: Int): Boolean = dayOfMonth in 1..31

    fun dayInMonth(month: YearMonth, dayOfMonth: Int): LocalDate =
        month.atDay(dayOfMonth.coerceIn(1, month.lengthOfMonth()))

    /**
     * Das n-te monatliche Vorkommen ausgehend vom [start]-Tag.
     * Der Tag des Monats bleibt der des Starttags (31. Jan. -> 28. Feb. -> 31. März).
     */
    fun addMonthsKeepingDay(start: LocalDate, months: Long): LocalDate =
        dayInMonth(YearMonth.from(start).plusMonths(months), start.dayOfMonth)

    fun diffDays(from: LocalDate, to: LocalDate): Int =
        ChronoUnit.DAYS.between(from, to).toInt()

    /** Alle Vorkommen von [dayOfMonth] im halboffenen Fenster [from, toExclusive). */
    fun occurrencesInWindow(
        dayOfMonth: Int,
        from: LocalDate,
        toExclusive: LocalDate,
    ): List<LocalDate> {
        if (!isDayOfMonth(dayOfMonth) || !toExclusive.isAfter(from)) return emptyList()
        val result = mutableListOf<LocalDate>()
        var month = YearMonth.from(from)
        val lastMonth = YearMonth.from(toExclusive)
        while (!month.isAfter(lastMonth)) {
            val occurrence = dayInMonth(month, dayOfMonth)
            if (!occurrence.isBefore(from) && occurrence.isBefore(toExclusive)) {
                result += occurrence
            }
            month = month.plusMonths(1)
        }
        return result
    }

    /**
     * Nächster Gehaltstag **strikt nach** [today] (Audit 20.10. #4):
     * Am Gehaltstag selbst gilt bereits der Zeitraum bis zum nächsten Gehalt,
     * sodass heute fällige Zahlungen in `[today, nextSalary)` mitzählen.
     */
    fun nextSalaryDay(today: LocalDate, salaryDay: Int?): LocalDate? {
        if (salaryDay == null || !isDayOfMonth(salaryDay)) return null
        val thisMonth = dayInMonth(YearMonth.from(today), salaryDay)
        return if (thisMonth.isAfter(today)) {
            thisMonth
        } else {
            dayInMonth(YearMonth.from(today).plusMonths(1), salaryDay)
        }
    }

    fun parseStrictDay(value: String?): LocalDate? {
        if (value == null) return null
        return runCatching { LocalDate.parse(value.trim()) }.getOrNull()
    }
}
