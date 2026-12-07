package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.PaymentSource
import app.kiumu.accura.data.model.UpcomingPayment
import java.time.LocalDate

object UpcomingKern {

    /** Eine Fälligkeit gilt als „kurz vor Gehalt“, wenn sie 1 bis 7 Kalendertage vor dem Gehalt liegt. */
    const val SHORTLY_BEFORE_SALARY_DAYS = 7

    fun isShortlyBeforeSalary(dueDay: LocalDate, salary: LocalDate): Boolean {
        val gap = CalendarKern.diffDays(dueDay, salary)
        return gap in 1..SHORTLY_BEFORE_SALARY_DAYS
    }

    /**
     * Alle Zahlungen im Fenster `[today, salary)`, chronologisch.
     * Heute fällige Zahlungen zählen mit, Zahlungen am nächsten Gehaltstag selbst nicht.
     */
    fun upcomingPayments(
        today: LocalDate,
        salary: LocalDate?,
        budgetItems: List<BudgetItemInput>,
        debts: List<DebtsKern.DebtDerived>,
    ): List<UpcomingPayment> {
        if (salary == null) return emptyList()
        val payments = mutableListOf<UpcomingPayment>()

        for (item in budgetItems) {
            val dueDayNum = item.dueDay ?: continue
            if (!item.active) continue
            val endDay = CalendarKern.parseStrictDay(item.contractEndDay)
            for (dueDay in CalendarKern.occurrencesInWindow(dueDayNum, today, salary)) {
                if (endDay != null && dueDay.isAfter(endDay)) continue
                payments += UpcomingPayment(
                    id = item.id,
                    name = item.label,
                    source = PaymentSource.BUDGET,
                    cents = item.monthlyAmountCents,
                    dueDay = dueDay,
                    dayOfMonth = dueDayNum,
                    daysUntilDue = CalendarKern.diffDays(today, dueDay),
                    isShortlyBeforeSalary = isShortlyBeforeSalary(dueDay, salary),
                )
            }
        }

        for (debt in debts) {
            for (row in debt.plan?.upcomingRows.orEmpty()) {
                if (!row.day.isBefore(salary)) break
                payments += UpcomingPayment(
                    id = debt.input.id,
                    name = debt.input.lender,
                    source = PaymentSource.DEBT,
                    cents = row.paymentCents,
                    dueDay = row.day,
                    dayOfMonth = row.day.dayOfMonth,
                    daysUntilDue = CalendarKern.diffDays(today, row.day),
                    isShortlyBeforeSalary = isShortlyBeforeSalary(row.day, salary),
                )
            }
        }

        return payments.sortedWith(
            compareBy<UpcomingPayment> { it.dueDay }.thenBy { it.name }.thenBy { it.id },
        )
    }
}
