package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.Cancellation
import app.kiumu.accura.data.model.CancellationState
import java.time.LocalDate
import java.time.YearMonth

/**
 * Letzter Kündigungstag nach §§ 187, 188 BGB rückwärts vom Vertragsende:
 * - Frist in Tagen: `Vertragsende - N Tage`
 * - Frist in Monaten: vom Tag nach dem Vertragsende N Monate zurück (fehlt der Tag, 1. des Folgemonats), davon Vortag.
 */
object NoticeKern {
    const val MAX_NOTICE_PERIOD_DAYS = 3_660
    const val MAX_NOTICE_PERIOD_MONTHS = 120

    fun lastNoticeDayByDays(contractEnd: LocalDate, days: Int): LocalDate =
        contractEnd.minusDays(days.toLong())

    fun lastNoticeDayByMonths(contractEnd: LocalDate, months: Int): LocalDate {
        val dayAfterEnd = contractEnd.plusDays(1)
        val day = dayAfterEnd.dayOfMonth
        val targetMonth = YearMonth.from(dayAfterEnd).minusMonths(months.toLong())
        val periodStart = if (day <= targetMonth.lengthOfMonth()) {
            targetMonth.atDay(day)
        } else {
            targetMonth.plusMonths(1).atDay(1)
        }
        return periodStart.minusDays(1)
    }

    fun cancellation(
        contractEndDay: String?,
        noticePeriodDays: Int?,
        noticePeriodMonths: Int?,
        today: LocalDate,
    ): Cancellation? {
        if (contractEndDay == null && noticePeriodDays == null && noticePeriodMonths == null) return null

        fun result(
            state: CancellationState,
            reason: String?,
            lastNoticeDay: LocalDate? = null,
        ) = Cancellation(
            state = state,
            contractEndDay = contractEndDay,
            noticePeriodDays = noticePeriodDays,
            noticePeriodMonths = noticePeriodMonths,
            lastNoticeDay = lastNoticeDay,
            daysUntilLastNoticeDay = lastNoticeDay?.let { CalendarKern.diffDays(today, it) },
            reason = reason,
        )

        val parsedEnd = if (contractEndDay != null) {
            CalendarKern.parseStrictDay(contractEndDay)
                ?: return result(CancellationState.INVALID, "Das Vertragsende ist kein gültiger Tag.")
        } else {
            null
        }

        if (noticePeriodDays != null && noticePeriodMonths != null) {
            return result(
                CancellationState.INVALID,
                "Die Kündigungsfrist steht in Tagen und in Monaten da. Es darf nur eine Angabe sein.",
            )
        }
        if ((noticePeriodDays != null && noticePeriodDays !in 0..MAX_NOTICE_PERIOD_DAYS) ||
            (noticePeriodMonths != null && noticePeriodMonths !in 0..MAX_NOTICE_PERIOD_MONTHS)
        ) {
            return result(CancellationState.INVALID, "Die Kündigungsfrist ist ungültig.")
        }
        if (parsedEnd == null) {
            return result(CancellationState.INCOMPLETE, "Das Vertragsende fehlt.")
        }
        if (noticePeriodDays == null && noticePeriodMonths == null) {
            return result(CancellationState.INCOMPLETE, "Die Kündigungsfrist fehlt.")
        }

        val lastNoticeDay = runCatching {
            when {
                noticePeriodMonths != null -> lastNoticeDayByMonths(parsedEnd, noticePeriodMonths)
                noticePeriodDays != null -> lastNoticeDayByDays(parsedEnd, noticePeriodDays)
                else -> null
            }
        }.getOrNull() ?: return result(CancellationState.INVALID, "Das Vertragsende ist kein gültiger Tag.")

        if (!lastNoticeDay.isBefore(today)) {
            return result(CancellationState.OPEN, null, lastNoticeDay)
        }
        val reason = if (parsedEnd.isBefore(today)) {
            "Das Vertragsende ist vorbei. Hat sich der Vertrag verlängert, trag das neue Ende ein, dann nennt accura den nächsten Kündigungstag."
        } else {
            "Der letzte Kündigungstag für dieses Vertragsende ist vorbei."
        }
        return result(CancellationState.PASSED, reason, lastNoticeDay)
    }
}
