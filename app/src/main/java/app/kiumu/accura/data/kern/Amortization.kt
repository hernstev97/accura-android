package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.ScheduleWarning
import java.time.LocalDate

object Amortization {

    const val MAX_PAYMENT_COUNT = 600
    const val PAYOFF_FEE_BPS_LONG = 100
    const val PAYOFF_FEE_BPS_SHORT = 50
    const val PAYOFF_SHORT_TERM_MONTHS = 12

    data class ScheduleRow(
        val index: Int,
        val day: LocalDate,
        val paymentCents: Long,
        val interestCents: Long,
        val principalCents: Long,
        val specialCents: Long,
        val balanceAfterCents: Long,
    )

    data class Schedule(
        val rows: List<ScheduleRow>,
        val totalInterestCents: Long,
        val totalPaidCents: Long,
        val residualCents: Long,
        val warnings: List<ScheduleWarning>,
    )

    data class AnchorComparison(
        val day: LocalDate,
        val bankCents: Long,
        val planCents: Long,
        val differenceCents: Long,
    )

    data class DebtPlan(
        val original: Schedule,
        val forward: Schedule,
        val anchor: AnchorComparison?,
        val balanceTodayCents: Long,
        val upcomingRows: List<ScheduleRow>,
        val appliedSinceAnchorCount: Int,
        val remainingInterestCents: Long,
        val remainingPaymentsTotalCents: Long,
        val lastPaymentDay: LocalDate?,
        /** Startdatum der aktuellen Zinsperiode für die anteilig aufgelaufenen Zinsen. */
        val currentPeriodStartDay: LocalDate?,
    )

    data class PayoffBound(
        val balanceCents: Long,
        val accruedInterestCents: Long,
        val feeCapCents: Long,
        val maxCents: Long,
        val feeBps: Int,
        val cappedByRemainingInterest: Boolean,
    )

    fun validateTerms(terms: LoanTermsInput): List<String> {
        val issues = mutableListOf<String>()
        if (terms.principalCents < 0L) {
            issues += "Der Startbetrag muss eine ganze Zahl in Cent ab 0 sein."
        }
        if (terms.nominalRateBps < 0 || terms.nominalRateBps > 10_000) {
            issues += "Der Sollzins muss zwischen 0 und 100 % liegen."
        }
        if (terms.monthlyPaymentCents < 0L) {
            issues += "Die Monatsrate muss eine ganze Zahl in Cent ab 0 sein."
        }
        if (terms.paymentCount < 1 || terms.paymentCount > MAX_PAYMENT_COUNT) {
            issues += "Die Anzahl der Raten muss zwischen 1 und $MAX_PAYMENT_COUNT liegen."
        }
        if (terms.finalPaymentCents != null && terms.finalPaymentCents < 0L) {
            issues += "Die Schlussrate muss eine ganze Zahl in Cent ab 0 sein."
        }
        if (terms.specialRepaymentYearlyCents != null && terms.specialRepaymentYearlyCents < 0L) {
            issues += "Die Sondertilgung muss eine ganze Zahl in Cent ab 0 sein."
        }
        return issues
    }

    fun buildSchedule(
        terms: LoanTermsInput,
        startAfterIndex: Int = 0,
        startBalanceCents: Long = terms.principalCents,
        specialRepaymentYearlyCents: Long = 0L,
    ): Schedule {
        var balance = startBalanceCents
        val rows = mutableListOf<ScheduleRow>()
        val warnings = linkedSetOf<ScheduleWarning>()

        for (index in (startAfterIndex + 1)..terms.paymentCount) {
            if (balance <= 0L) break
            val interest = Money.monthlyInterestCents(balance, terms.nominalRateBps)
            val due = balance + interest
            val isLast = index == terms.paymentCount
            val payment = if (isLast) {
                terms.finalPaymentCents ?: due
            } else {
                minOf(terms.monthlyPaymentCents, due)
            }
            if (payment < interest) warnings += ScheduleWarning.PAYMENT_BELOW_INTEREST
            if (isLast && terms.finalPaymentCents == null && terms.monthlyPaymentCents > 0L && payment > terms.monthlyPaymentCents * 2L) {
                warnings += ScheduleWarning.FINAL_PAYMENT_FAR_FROM_RATE
            }
            var balanceAfter = due - payment
            val special = if (extraPaymentApplies(extra = specialRepaymentYearlyCents, index = index, isLast = isLast, balanceAfter = balanceAfter)) {
                minOf(specialRepaymentYearlyCents, balanceAfter)
            } else {
                0L
            }
            balanceAfter -= special
            rows += ScheduleRow(
                index = index,
                day = CalendarKern.addMonthsKeepingDay(terms.firstPaymentDay, (index - 1).toLong()),
                paymentCents = payment,
                interestCents = interest,
                principalCents = payment - interest,
                specialCents = special,
                balanceAfterCents = balanceAfter,
            )
            balance = balanceAfter
        }

        val last = rows.lastOrNull()
        if (last != null && last.index == terms.paymentCount && balance != 0L) {
            warnings += ScheduleWarning.UNEXPECTED_RESIDUAL
        }

        return Schedule(
            rows = rows,
            totalInterestCents = Money.sumCents(rows.map { it.interestCents }),
            totalPaidCents = Money.sumCents(rows.map { it.paymentCents + it.specialCents }),
            residualCents = balance,
            warnings = warnings.toList(),
        )
    }

    private fun extraPaymentApplies(extra: Long, index: Int, isLast: Boolean, balanceAfter: Long): Boolean =
        extra > 0L && !isLast && index % 12 == 0 && balanceAfter > 0L

    fun planDebt(terms: LoanTermsInput, anchor: BankAnchorInput?, today: LocalDate): DebtPlan {
        val original = buildSchedule(terms)

        var startAfterIndex = 0
        var startBalance = terms.principalCents
        var anchorInfo: AnchorComparison? = null
        var lastElapsedDay: LocalDate? = null

        if (anchor != null) {
            val elapsed = original.rows.filter { !it.day.isAfter(anchor.day) }
            startAfterIndex = elapsed.lastOrNull()?.index ?: 0
            lastElapsedDay = elapsed.lastOrNull()?.day
            startBalance = anchor.balanceCents
            val planCents = elapsed.lastOrNull()?.balanceAfterCents ?: terms.principalCents
            anchorInfo = AnchorComparison(
                day = anchor.day,
                bankCents = anchor.balanceCents,
                planCents = planCents,
                differenceCents = anchor.balanceCents - planCents,
            )
        }

        val forward = if (anchor != null) {
            buildSchedule(terms, startAfterIndex = startAfterIndex, startBalanceCents = startBalance)
        } else {
            original
        }

        val paid = forward.rows.filter { it.day.isBefore(today) }
        val upcomingRows = forward.rows.filter { !it.day.isBefore(today) }
        val lastPaid = paid.lastOrNull()
        val balanceToday = lastPaid?.balanceAfterCents ?: startBalance

        val currentPeriodStartDay: LocalDate? = when {
            upcomingRows.isEmpty() -> null
            lastPaid != null -> lastPaid.day
            lastElapsedDay != null -> lastElapsedDay
            anchor != null -> anchor.day
            else -> CalendarKern.addMonthsKeepingDay(terms.firstPaymentDay, -1L)
        }

        return DebtPlan(
            original = original,
            forward = forward,
            anchor = anchorInfo,
            balanceTodayCents = balanceToday,
            upcomingRows = upcomingRows,
            appliedSinceAnchorCount = paid.size,
            remainingInterestCents = Money.sumCents(upcomingRows.map { it.interestCents }),
            remainingPaymentsTotalCents = Money.sumCents(upcomingRows.map { it.paymentCents }),
            lastPaymentDay = upcomingRows.lastOrNull()?.day,
            currentPeriodStartDay = currentPeriodStartDay,
        )
    }

    /**
     * Ablösesumme-Obergrenze inkl. seit letzter Rate aufgelaufener Zinsen (Audit 20.10. #5)
     * plus gesetzliche Vorfälligkeitsentschädigung nach § 502 BGB (1 % bzw. 0,5 %, gedeckelt auf Restzinsen).
     */
    fun payoffUpperBound(
        balanceCents: Long,
        remainingPaymentCount: Int,
        remainingInterestCents: Long,
        accruedInterestCents: Long = 0L,
    ): PayoffBound {
        val feeBps = if (remainingPaymentCount > PAYOFF_SHORT_TERM_MONTHS) PAYOFF_FEE_BPS_LONG else PAYOFF_FEE_BPS_SHORT
        if (balanceCents <= 0L) {
            return PayoffBound(
                balanceCents = balanceCents,
                accruedInterestCents = 0L,
                feeCapCents = 0L,
                maxCents = balanceCents,
                feeBps = feeBps,
                cappedByRemainingInterest = false,
            )
        }
        val byPercent = Money.mulDivRound(balanceCents, feeBps.toLong(), 10_000L)
        val interestCapCents = (remainingInterestCents - accruedInterestCents).coerceAtLeast(0L)
        val capped = byPercent > interestCapCents
        val feeCapCents = if (capped) interestCapCents else byPercent
        return PayoffBound(
            balanceCents = balanceCents,
            accruedInterestCents = accruedInterestCents,
            feeCapCents = feeCapCents,
            maxCents = balanceCents + accruedInterestCents + feeCapCents,
            feeBps = feeBps,
            cappedByRemainingInterest = capped,
        )
    }

    /** Anteilige Zinsen seit letzter Rate bzw. seit Bankstand bis [today]. */
    fun accruedInterestSinceLastRate(plan: DebtPlan, today: LocalDate): Long {
        val nextRow = plan.upcomingRows.firstOrNull() ?: return 0L
        val periodStart = plan.currentPeriodStartDay ?: return 0L
        if (!today.isAfter(periodStart) || nextRow.interestCents <= 0L) return 0L
        val totalPeriodDays = CalendarKern.diffDays(periodStart, nextRow.day).coerceAtLeast(1)
        val elapsedDays = CalendarKern.diffDays(periodStart, today).coerceIn(0, totalPeriodDays)
        return Money.mulDivRound(nextRow.interestCents, elapsedDays.toLong(), totalPeriodDays.toLong())
    }
}
