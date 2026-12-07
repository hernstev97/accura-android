package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.AccountView
import app.kiumu.accura.data.model.BudgetLine
import app.kiumu.accura.data.model.BudgetModel
import app.kiumu.accura.data.model.BudgetStatus
import app.kiumu.accura.data.model.CategoryShare
import app.kiumu.accura.data.model.DataAge
import app.kiumu.accura.data.model.DataAgeItem
import app.kiumu.accura.data.model.DataAgeKind
import app.kiumu.accura.data.model.DebtScheduleModel
import app.kiumu.accura.data.model.DebtScheduleRow
import app.kiumu.accura.data.model.DebtState
import app.kiumu.accura.data.model.DebtTerms
import app.kiumu.accura.data.model.DebtView
import app.kiumu.accura.data.model.DebtsModel
import app.kiumu.accura.data.model.Deviation
import app.kiumu.accura.data.model.HintsModel
import app.kiumu.accura.data.model.IncomePart
import app.kiumu.accura.data.model.IncomePartKey
import app.kiumu.accura.data.model.IncomeSplit
import app.kiumu.accura.data.model.Metric
import app.kiumu.accura.data.model.MetricKind
import app.kiumu.accura.data.model.MetricStatus
import app.kiumu.accura.data.model.MetricUnit
import app.kiumu.accura.data.model.NecessityGroup
import app.kiumu.accura.data.model.NextPayment
import app.kiumu.accura.data.model.NextRelief
import app.kiumu.accura.data.model.OverviewModel
import app.kiumu.accura.data.model.Payoff
import app.kiumu.accura.data.model.PocketView
import app.kiumu.accura.data.model.RateLine
import app.kiumu.accura.data.model.ReliefGroup
import app.kiumu.accura.data.model.ScheduleRowState
import app.kiumu.accura.data.model.UpcomingModel
import java.time.LocalDate

/**
 * Reine Sicht-Funktionen auf [FinanceInput], die die Vertragsmodelle für alle Ansichten liefern.
 */
object ViewsKern {

    fun dataAgeItems(derived: DeriveKern.Derived): List<DataAgeItem> {
        val today = derived.today
        val items = mutableListOf<DataAgeItem>()
        for (account in derived.accounts) {
            val stand = DeriveKern.standView(account.stand, today)
            if (stand != null) {
                items += DataAgeItem(
                    kind = DataAgeKind.ACCOUNT,
                    id = account.id,
                    name = account.name,
                    day = stand.day,
                    ageDays = stand.ageDays,
                    stale = stand.stale,
                )
            }
        }
        for (pocket in derived.pockets) {
            val stand = DeriveKern.standView(pocket.stand, today)
            if (stand != null) {
                items += DataAgeItem(
                    kind = DataAgeKind.POCKET,
                    id = pocket.id,
                    name = pocket.name,
                    day = stand.day,
                    ageDays = stand.ageDays,
                    stale = stand.stale,
                )
            }
        }
        // Abbezahlte Kredite zählen nicht ins Datenalter (Audit 20.10.).
        for (debt in derived.debts) {
            if (!debt.outstanding) continue
            val anchor = debt.plan?.anchor ?: continue
            items += DataAgeItem(
                kind = DataAgeKind.DEBT,
                id = debt.input.id,
                name = debt.input.lender,
                day = anchor.day,
                ageDays = Freshness.ageInDays(anchor.day, today),
                stale = Freshness.isStale(anchor.day, today, Freshness.DEBT_ANCHOR_STALE_AFTER_DAYS),
            )
        }
        return items.sortedWith(compareBy<DataAgeItem> { it.day }.thenBy { it.name })
    }

    fun buildOverview(input: FinanceInput): OverviewModel {
        val d = DeriveKern.derive(input)
        val today = d.today
        val items = dataAgeItems(d)

        val incomeSplit = if (d.split == null || input.incomeCents == null) {
            null
        } else {
            val parts = listOf(
                IncomePartKey.EXPENSES to d.split.expensesCents,
                IncomePartKey.RATES to d.split.ratesCents,
                IncomePartKey.RESERVES to d.split.reservesCents,
                IncomePartKey.FREE to d.split.freeCents,
            )
            val cents = parts.map { it.second }
            val shares = Money.splitBps(cents, input.incomeCents)
            val percents = Money.splitWholePercent(cents, input.incomeCents)
            IncomeSplit(
                incomeCents = input.incomeCents,
                parts = parts.mapIndexed { index, (key, value) ->
                    IncomePart(
                        key = key,
                        cents = value,
                        shareBps = shares[index],
                        sharePercent = percents[index],
                    )
                },
            )
        }

        val relief = d.debtAggregates.relief.firstOrNull()
        val hasActiveData = input.accounts.any { it.active } ||
            input.budgetItems.any { it.active } ||
            input.debts.any { it.active } ||
            input.incomeCents != null

        return OverviewModel(
            today = today,
            salaryStatus = d.salaryStatus,
            isEmpty = !hasActiveData,
            accounts = d.accounts.map { AccountView(it.id, it.name, it.kind, DeriveKern.standView(it.stand, today)) },
            pockets = d.pockets.map { PocketView(it.id, it.accountId, it.name, DeriveKern.standView(it.stand, today)) },
            accountsTotal = d.metrics.accountsTotal,
            pocketsTotal = d.metrics.pocketsTotal,
            availableUntilSalary = d.metrics.availableUntilSalary,
            dailyAllowance = d.metrics.dailyAllowance,
            weeklyAllowance = d.metrics.weeklyAllowance,
            daysUntilSalary = d.daysUntilSalary,
            freeMonthly = d.metrics.freeMonthly,
            bufferMonths = d.metrics.bufferMonths,
            netWorth = d.metrics.netWorth,
            debtRemaining = d.debtAggregates.remaining,
            debtFreeDay = d.debtAggregates.debtFreeDay,
            incomeSplit = incomeSplit,
            nextRelief = relief?.let {
                NextRelief(
                    freeFromMonth = it.freeFromMonth,
                    monthlyReliefCents = it.monthlyReliefCents,
                    freeAfterCents = d.metrics.freeMonthly.value?.plus(it.monthlyReliefCents),
                    events = it.events,
                )
            },
            dataAge = DataAge(
                oldestDay = items.firstOrNull()?.day,
                oldestAgeDays = items.firstOrNull()?.ageDays,
                staleCount = items.count { it.stale },
                items = items,
            ),
        )
    }

    fun buildBudget(input: FinanceInput): BudgetModel {
        val d = DeriveKern.derive(input)
        val income = input.incomeCents
        val ratesCents = d.debtAggregates.monthlyRatesCents
        val plannedCents = d.budget.plannedCents + ratesCents
        val free = d.metrics.freeMonthly.value

        val status = when {
            d.budget.items.isEmpty() && ratesCents == 0L -> BudgetStatus.EMPTY
            income == null || free == null -> BudgetStatus.INCOME_MISSING
            free < 0L -> BudgetStatus.OVERDRAWN
            else -> BudgetStatus.WITHIN_BUDGET
        }

        fun share(cents: Long): Int? = income?.let { Money.ratioBps(cents, it) }

        return BudgetModel(
            today = d.today,
            status = status,
            incomeCents = income,
            plannedCents = plannedCents,
            expensesCents = d.budget.expensesCents,
            reservesCents = d.budget.reservesCents,
            ratesCents = ratesCents,
            freeMonthly = d.metrics.freeMonthly,
            deficitCents = if (free != null && free < 0L) -free else null,
            utilizationBps = share(plannedCents),
            necessityGroups = d.budget.byNecessity.map { (necessity, totalCents) ->
                NecessityGroup(
                    necessity = necessity,
                    totalCents = totalCents,
                    shareBps = share(totalCents),
                    items = d.budget.items
                        .filter { it.necessity == necessity }
                        .map {
                            BudgetLine(
                                id = it.id,
                                label = it.label,
                                kind = it.kind,
                                category = it.category,
                                monthlyAmountCents = it.monthlyAmountCents,
                                dueDay = it.dueDay,
                            )
                        },
                )
            },
            categories = d.budget.byCategory.map { (category, totalCents) ->
                CategoryShare(category = category, totalCents = totalCents, shareBps = share(totalCents))
            },
            rates = d.debtAggregates.runningDebts.map { debt ->
                RateLine(
                    debtId = debt.input.id,
                    lender = debt.input.lender,
                    monthlyPaymentCents = debt.input.terms.monthlyPaymentCents,
                )
            },
        )
    }

    private fun debtBalanceMetric(state: DebtsKern.DebtDerived, today: LocalDate): Metric {
        val plan = state.plan
            ?: return MetricFactory.unavailable(
                key = "debtBalance",
                unit = MetricUnit.CENTS,
                kind = MetricKind.CALCULATED,
                reason = state.issues.firstOrNull() ?: "Vertragsdaten fehlen.",
                today = today,
            )
        val anchor = plan.anchor
        val pure = anchor != null && plan.appliedSinceAnchorCount == 0
        return MetricFactory.metric(
            key = "debtBalance",
            unit = MetricUnit.CENTS,
            kind = if (pure) MetricKind.ACTUAL else MetricKind.CALCULATED,
            today = today,
            value = state.balanceTodayCents,
            status = if (state.anchorStale) MetricStatus.STALE else MetricStatus.OK,
            reason = when {
                state.anchorStale -> "Der Bankstand ist älter als 90 Tage."
                anchor == null -> "Noch kein Bankstand eingetragen, der Wert folgt dem Vertrag."
                else -> null
            },
            oldestDataDay = anchor?.day,
            steps = listOf(
                if (anchor != null) {
                    MetricFactory.Steps.start("Bankstand", cents = anchor.bankCents, day = anchor.day)
                } else {
                    MetricFactory.Steps.start("Startbetrag laut Vertrag", cents = state.input.terms.principalCents)
                },
                MetricFactory.Steps.note("Raten seit dem Ausgangspunkt nach Plan", count = plan.appliedSinceAnchorCount),
                MetricFactory.Steps.result("Restschuld nach Plan", cents = state.balanceTodayCents),
            ),
        )
    }

    private fun debtView(state: DebtsKern.DebtDerived, today: LocalDate): DebtView {
        val input = state.input
        val plan = state.plan
        val next = plan?.upcomingRows?.firstOrNull()
        return DebtView(
            id = input.id,
            lender = input.lender,
            kind = input.kind,
            note = input.note,
            state = if (plan != null) DebtState.OK else DebtState.INVALID,
            issues = state.issues,
            balance = debtBalanceMetric(state, today),
            terms = DebtTerms(
                principalCents = input.terms.principalCents,
                nominalRateBps = input.terms.nominalRateBps,
                effectiveRateBps = input.effectiveRateBps,
                monthlyPaymentCents = input.terms.monthlyPaymentCents,
                firstPaymentDay = input.terms.firstPaymentDay,
                paymentCount = input.terms.paymentCount,
                finalPaymentCents = input.terms.finalPaymentCents,
                specialRepaymentYearlyCents = input.terms.specialRepaymentYearlyCents,
            ),
            nextPayment = next?.let { NextPayment(it.day, it.paymentCents) },
            lastPaymentDay = plan?.lastPaymentDay,
            remainingPaymentCount = plan?.upcomingRows?.size ?: 0,
            remainingTotalCents = plan?.remainingPaymentsTotalCents ?: 0L,
            interestToEndCents = plan?.remainingInterestCents ?: 0L,
            payoff = state.payoff?.let {
                Payoff(
                    balanceCents = it.bound.balanceCents,
                    feeCapCents = it.bound.feeCapCents,
                    maxCents = it.bound.maxCents,
                    feeBps = it.bound.feeBps,
                    source = it.source,
                    cappedByRemainingInterest = it.bound.cappedByRemainingInterest,
                    accruedInterestCents = it.bound.accruedInterestCents,
                )
            },
            deviation = plan?.anchor?.let { anchor ->
                Deviation(
                    day = anchor.day,
                    bankCents = anchor.bankCents,
                    planCents = anchor.planCents,
                    differenceCents = anchor.differenceCents,
                    ageDays = Freshness.ageInDays(anchor.day, today),
                    stale = state.anchorStale,
                )
            },
            specialRepaymentExample = state.specialExample,
            warnings = if (plan != null) (plan.original.warnings + plan.forward.warnings).distinct() else emptyList(),
        )
    }

    fun buildDebts(input: FinanceInput): DebtsModel {
        val d = DeriveKern.derive(input)
        val agg = d.debtAggregates
        val free = d.metrics.freeMonthly.value
        var cumulative = 0L
        return DebtsModel(
            today = d.today,
            debts = d.debts.map { debtView(it, d.today) },
            remaining = agg.remaining,
            payoffMax = agg.payoffMax,
            interestToEnd = agg.interestToEnd,
            extraCostVsPayoff = agg.extraCostVsPayoff,
            debtFreeDay = agg.debtFreeDay,
            monthlyRatesCents = agg.monthlyRatesCents,
            relief = agg.relief.map { group ->
                cumulative += group.monthlyReliefCents
                ReliefGroup(
                    freeFromMonth = group.freeFromMonth,
                    monthlyReliefCents = group.monthlyReliefCents,
                    events = group.events.toList(),
                    freeAfterCents = free?.plus(cumulative),
                )
            },
            trajectory = agg.trajectory,
        )
    }

    fun buildDebtSchedule(input: FinanceInput, debtId: String): DebtScheduleModel? {
        val state = DeriveKern.derive(input).debts.firstOrNull { it.input.id == debtId } ?: return null
        val plan = state.plan ?: return null
        return DebtScheduleModel(
            today = input.today,
            debtId = debtId,
            lender = state.input.lender,
            rows = plan.forward.rows.map { row ->
                DebtScheduleRow(
                    index = row.index,
                    day = row.day,
                    paymentCents = row.paymentCents,
                    interestCents = row.interestCents,
                    principalCents = row.principalCents,
                    specialCents = row.specialCents,
                    balanceAfterCents = row.balanceAfterCents,
                    state = if (row.day.isBefore(input.today)) ScheduleRowState.PAID else ScheduleRowState.UPCOMING,
                )
            },
            residualCents = plan.forward.residualCents,
            totalInterestCents = plan.forward.totalInterestCents,
            warnings = plan.forward.warnings,
        )
    }

    fun buildUpcoming(input: FinanceInput): UpcomingModel {
        val d = DeriveKern.derive(input)
        return UpcomingModel(
            today = d.today,
            salaryStatus = d.salaryStatus,
            nextSalaryDay = d.nextSalary,
            daysUntilSalary = d.daysUntilSalary,
            payments = d.payments,
            pendingPayments = d.metrics.pendingPayments,
            accountsTotal = d.metrics.accountsTotal,
            availableUntilSalary = d.metrics.availableUntilSalary,
            dailyAllowance = d.metrics.dailyAllowance,
        )
    }

    fun buildHints(input: FinanceInput): HintsModel = HintsKern.buildHints(input)
}
