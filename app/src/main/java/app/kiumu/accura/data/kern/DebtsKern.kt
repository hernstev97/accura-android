package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.Metric
import app.kiumu.accura.data.model.MetricKind
import app.kiumu.accura.data.model.MetricStatus
import app.kiumu.accura.data.model.MetricUnit
import app.kiumu.accura.data.model.PayoffSource
import app.kiumu.accura.data.model.ReliefEvent
import app.kiumu.accura.data.model.SpecialRepaymentExample
import app.kiumu.accura.data.model.Step
import app.kiumu.accura.data.model.TrajectoryPoint
import java.time.LocalDate
import java.time.YearMonth

object DebtsKern {

    data class PayoffState(
        val bound: Amortization.PayoffBound,
        val source: PayoffSource,
    )

    data class DebtDerived(
        val input: DebtInput,
        val issues: List<String>,
        val plan: Amortization.DebtPlan?,
        val running: Boolean,
        val outstanding: Boolean,
        val balanceTodayCents: Long,
        val payoff: PayoffState?,
        val specialExample: SpecialRepaymentExample?,
        val anchorStale: Boolean,
    )

    data class ReliefGroupInternal(
        val freeFromMonth: YearMonth,
        var monthlyReliefCents: Long,
        val events: MutableList<ReliefEvent>,
    )

    data class DebtAggregates(
        val remaining: Metric,
        val payoffMax: Metric,
        val interestToEnd: Metric,
        val extraCostVsPayoff: Metric,
        val debtFreeDay: Metric,
        val monthlyRatesCents: Long,
        val runningDebts: List<DebtDerived>,
        val relief: List<ReliefGroupInternal>,
        val trajectory: List<TrajectoryPoint>,
    )

    fun deriveDebt(input: DebtInput, today: LocalDate): DebtDerived {
        val issues = Amortization.validateTerms(input.terms)
        if (issues.isNotEmpty()) {
            return DebtDerived(
                input = input,
                issues = issues,
                plan = null,
                running = false,
                outstanding = false,
                balanceTodayCents = 0L,
                payoff = null,
                specialExample = null,
                anchorStale = false,
            )
        }

        val anchor = input.anchor?.takeIf { !it.day.isAfter(today) }
        val plan = Amortization.planDebt(input.terms, anchor, today)
        val running = plan.upcomingRows.isNotEmpty()
        val balance = plan.balanceTodayCents

        val bankQuote = anchor?.payoffQuoteCents?.takeIf { plan.appliedSinceAnchorCount == 0 }
        val payoff: PayoffState = if (bankQuote != null) {
            val bound = Amortization.payoffUpperBound(balance, plan.upcomingRows.size, plan.remainingInterestCents)
            PayoffState(
                bound = bound.copy(
                    accruedInterestCents = 0L,
                    feeCapCents = bankQuote - balance,
                    maxCents = bankQuote,
                    cappedByRemainingInterest = false,
                ),
                source = PayoffSource.BANK,
            )
        } else {
            val accrued = Amortization.accruedInterestSinceLastRate(plan, today)
            val bound = Amortization.payoffUpperBound(
                balanceCents = balance,
                remainingPaymentCount = plan.upcomingRows.size,
                remainingInterestCents = plan.remainingInterestCents,
                accruedInterestCents = accrued,
            )
            PayoffState(bound = bound, source = PayoffSource.ESTIMATED)
        }

        var specialExample: SpecialRepaymentExample? = null
        val yearly = input.terms.specialRepaymentYearlyCents
        val first = plan.upcomingRows.firstOrNull()
        if (yearly != null && yearly > 0L && first != null) {
            val example = Amortization.buildSchedule(
                terms = input.terms,
                startAfterIndex = first.index - 1,
                startBalanceCents = balance,
                specialRepaymentYearlyCents = yearly,
            )
            val lastRow = example.rows.lastOrNull()
            specialExample = SpecialRepaymentExample(
                yearlyCents = yearly,
                endDay = lastRow?.day,
                remainingInterestCents = example.totalInterestCents,
                interestSavedCents = plan.remainingInterestCents - example.totalInterestCents,
                paymentsSaved = plan.upcomingRows.size - example.rows.size,
            )
        }

        return DebtDerived(
            input = input,
            issues = issues,
            plan = plan,
            running = running,
            outstanding = running || balance > 0L,
            balanceTodayCents = balance,
            payoff = payoff,
            specialExample = specialExample,
            anchorStale = anchor != null && Freshness.isStale(anchor.day, today, Freshness.DEBT_ANCHOR_STALE_AFTER_DAYS),
        )
    }

    fun deriveDebts(inputs: List<DebtInput>, today: LocalDate): List<DebtDerived> =
        inputs.filter { it.active }
            .sortByOrder({ it.order }, { it.id })
            .map { deriveDebt(it, today) }

    fun aggregateDebts(states: List<DebtDerived>, today: LocalDate): DebtAggregates {
        val included = states.filter { it.outstanding }
        val running = states.filter { it.running }
        val invalid = states.filter { it.issues.isNotEmpty() }

        // Abbezahlte Kredite zählen nicht ins Datenalter (Audit 20.10.).
        val oldestAnchor = included.fold<DebtDerived, LocalDate?>(null) { oldest, state ->
            MetricFactory.olderDay(oldest, state.plan?.anchor?.day)
        }
        val anyStale = included.any { it.anchorStale }

        fun blocked(key: String, unit: MetricUnit, kind: MetricKind): Metric? =
            if (invalid.isNotEmpty()) {
                MetricFactory.unavailable(
                    key = key,
                    unit = unit,
                    kind = kind,
                    reason = "Bei ${invalid.size} Kredit(en) sind die Vertragsdaten unvollständig oder ungültig.",
                    today = today,
                )
            } else {
                null
            }

        val status = if (anyStale) MetricStatus.STALE else MetricStatus.OK
        val staleReason = if (anyStale) "Ein Bankstand ist älter als 90 Tage." else null
        val noAnchorNote = if (included.any { it.input.anchor == null }) {
            MetricFactory.Steps.note("Für Kredite ohne Bankstand folgt der Wert dem Vertrag.")
        } else {
            null
        }
        fun withNote(list: List<Step>): List<Step> = if (noAnchorNote != null) list + noAnchorNote else list

        val remainingTotal = Money.sumCents(included.map { it.balanceTodayCents })
        val remaining = blocked("debtRemaining", MetricUnit.CENTS, MetricKind.CALCULATED)
            ?: MetricFactory.metric(
                key = "debtRemaining",
                unit = MetricUnit.CENTS,
                kind = MetricKind.CALCULATED,
                today = today,
                value = remainingTotal,
                status = status,
                reason = staleReason,
                oldestDataDay = oldestAnchor,
                steps = withNote(
                    included.map { MetricFactory.Steps.plus(it.input.lender, cents = it.balanceTodayCents) } +
                        MetricFactory.Steps.result("Restschuld nach Plan", cents = remainingTotal),
                ),
            )

        val payoffTotal = Money.sumCents(included.map { it.payoff?.bound?.maxCents ?: 0L })
        val payoffSteps = included.flatMap { state ->
            buildList {
                add(MetricFactory.Steps.plus("${state.input.lender}: Restschuld", cents = state.balanceTodayCents))
                val p = state.payoff
                if (p != null && p.bound.accruedInterestCents > 0L) {
                    add(MetricFactory.Steps.plus("${state.input.lender}: Aufgelaufene Zinsen", cents = p.bound.accruedInterestCents))
                }
                if (p != null && p.bound.feeCapCents != 0L) {
                    val label = if (p.source == PayoffSource.BANK) {
                        "${state.input.lender}: Entschädigung laut Bank"
                    } else {
                        "${state.input.lender}: Entschädigung höchstens"
                    }
                    add(MetricFactory.Steps.plus(label, cents = p.bound.feeCapCents))
                }
            }
        } + MetricFactory.Steps.result("Ablösesumme höchstens", cents = payoffTotal)

        val payoffMax = blocked("payoffMax", MetricUnit.CENTS, MetricKind.ESTIMATED)
            ?: MetricFactory.metric(
                key = "payoffMax",
                unit = MetricUnit.CENTS,
                kind = MetricKind.ESTIMATED,
                today = today,
                value = payoffTotal,
                status = status,
                reason = staleReason,
                oldestDataDay = oldestAnchor,
                steps = withNote(payoffSteps),
            )

        val interestTotal = Money.sumCents(running.mapNotNull { it.plan?.remainingInterestCents })
        val interestToEnd = blocked("interestToEnd", MetricUnit.CENTS, MetricKind.CALCULATED)
            ?: MetricFactory.metric(
                key = "interestToEnd",
                unit = MetricUnit.CENTS,
                kind = MetricKind.CALCULATED,
                today = today,
                value = interestTotal,
                status = status,
                reason = staleReason,
                oldestDataDay = oldestAnchor,
                steps = running.mapNotNull { state ->
                    state.plan?.let { MetricFactory.Steps.plus(state.input.lender, cents = it.remainingInterestCents) }
                } + MetricFactory.Steps.result("Zinsen bis Laufzeitende", cents = interestTotal),
            )

        val scheduledTotal = Money.sumCents(running.mapNotNull { it.plan?.remainingPaymentsTotalCents })
        val runningPayoff = Money.sumCents(running.map { it.payoff?.bound?.maxCents ?: 0L })
        val extra = scheduledTotal - runningPayoff
        val extraCostVsPayoff = blocked("extraCostVsPayoff", MetricUnit.CENTS, MetricKind.ESTIMATED)
            ?: MetricFactory.metric(
                key = "extraCostVsPayoff",
                unit = MetricUnit.CENTS,
                kind = MetricKind.ESTIMATED,
                today = today,
                value = extra,
                status = status,
                reason = staleReason,
                oldestDataDay = oldestAnchor,
                steps = listOf(
                    MetricFactory.Steps.start("Noch planmäßig zu zahlen", cents = scheduledTotal),
                    MetricFactory.Steps.minus("Ablösesumme höchstens", cents = runningPayoff),
                    MetricFactory.Steps.result("Mehrkosten gegenüber sofortiger Ablösung", cents = extra),
                ),
            )

        val lastDays = running.mapNotNull { it.plan?.lastPaymentDay }
        val stuck = included.filter { !it.running }
        val debtFree = lastDays.maxOrNull()
        val debtFreeDay = blocked("debtFreeDay", MetricUnit.DAY, MetricKind.CALCULATED)
            ?: if (stuck.isNotEmpty()) {
                MetricFactory.unavailable(
                    key = "debtFreeDay",
                    unit = MetricUnit.DAY,
                    kind = MetricKind.CALCULATED,
                    reason = "Laut Bankstand ist noch Schuld offen, der Plan sieht aber keine Rate mehr vor.",
                    today = today,
                )
            } else {
                MetricFactory.metric(
                    key = "debtFreeDay",
                    unit = MetricUnit.DAY,
                    kind = MetricKind.CALCULATED,
                    today = today,
                    day = debtFree,
                    status = status,
                    reason = if (debtFree == null) "Keine laufenden Schulden." else staleReason,
                    oldestDataDay = oldestAnchor,
                    steps = running.mapNotNull { state ->
                        state.plan?.lastPaymentDay?.let { MetricFactory.Steps.note(state.input.lender, day = it) }
                    } + if (debtFree != null) listOf(MetricFactory.Steps.result("Letzte Rate aller Kredite", day = debtFree)) else emptyList(),
                )
            }

        val monthlyRatesCents = Money.sumCents(running.map { it.input.terms.monthlyPaymentCents })

        val events = running
            .mapNotNull { state ->
                val lastDay = state.plan?.lastPaymentDay ?: return@mapNotNull null
                ReliefEvent(
                    debtId = state.input.id,
                    lender = state.input.lender,
                    lastPaymentDay = lastDay,
                    monthlyReliefCents = state.input.terms.monthlyPaymentCents,
                )
            }
            .sortedWith(compareBy<ReliefEvent> { it.lastPaymentDay }.thenBy { it.lender })

        val groups = linkedMapOf<YearMonth, ReliefGroupInternal>()
        for (event in events) {
            val freeFromMonth = YearMonth.from(event.lastPaymentDay).plusMonths(1)
            val existing = groups[freeFromMonth]
            if (existing != null) {
                existing.monthlyReliefCents += event.monthlyReliefCents
                existing.events += event
            } else {
                groups[freeFromMonth] = ReliefGroupInternal(
                    freeFromMonth = freeFromMonth,
                    monthlyReliefCents = event.monthlyReliefCents,
                    events = mutableListOf(event),
                )
            }
        }

        return DebtAggregates(
            remaining = remaining,
            payoffMax = payoffMax,
            interestToEnd = interestToEnd,
            extraCostVsPayoff = extraCostVsPayoff,
            debtFreeDay = debtFreeDay,
            monthlyRatesCents = monthlyRatesCents,
            runningDebts = running,
            relief = groups.values.toList(),
            trajectory = trajectory(included, today),
        )
    }

    private fun trajectory(states: List<DebtDerived>, today: LocalDate): List<TrajectoryPoint> {
        val months = sortedSetOf<YearMonth>()
        for (state in states) {
            for (row in state.plan?.upcomingRows.orEmpty()) {
                months += YearMonth.from(row.day)
            }
        }
        val points = mutableListOf(
            TrajectoryPoint(
                day = today,
                month = YearMonth.from(today),
                balanceCents = Money.sumCents(states.map { it.balanceTodayCents }),
            ),
        )
        for (month in months) {
            val total = Money.sumCents(
                states.map { state ->
                    val rows = state.plan?.upcomingRows.orEmpty().filter { !YearMonth.from(it.day).isAfter(month) }
                    rows.lastOrNull()?.balanceAfterCents ?: state.balanceTodayCents
                },
            )
            points += TrajectoryPoint(day = null, month = month, balanceCents = total)
        }
        return points
    }
}
