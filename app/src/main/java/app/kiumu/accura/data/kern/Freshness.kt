package app.kiumu.accura.data.kern

import java.time.LocalDate

object Freshness {
    /** Ab so vielen Tagen gilt ein Konto- oder Pocket-Stand als alt. */
    const val BALANCE_STALE_AFTER_DAYS = 7

    /** Ab so vielen Tagen gilt ein bestätigter Kreditstand als alt. */
    const val DEBT_ANCHOR_STALE_AFTER_DAYS = 90

    fun ageInDays(day: LocalDate, today: LocalDate): Int =
        CalendarKern.diffDays(day, today).coerceAtLeast(0)

    fun isStale(day: LocalDate, today: LocalDate, thresholdDays: Int): Boolean =
        ageInDays(day, today) > thresholdDays
}
