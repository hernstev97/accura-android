package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.Metric
import app.kiumu.accura.data.model.MetricKind
import app.kiumu.accura.data.model.MetricStatus
import app.kiumu.accura.data.model.MetricUnit
import app.kiumu.accura.data.model.Necessity
import app.kiumu.accura.data.model.SalaryStatus
import app.kiumu.accura.data.model.Stand
import app.kiumu.accura.data.model.UpcomingPayment
import java.time.LocalDate

object DeriveKern {

    const val SALARY_MISSING_REASON = "Der Gehaltstag fehlt."

    data class IncomeSplitValues(
        val expensesCents: Long,
        val ratesCents: Long,
        val reservesCents: Long,
        val freeCents: Long,
    )

    data class DerivedMetrics(
        val accountsTotal: Metric,
        val pocketsTotal: Metric,
        val pendingPayments: Metric,
        val availableUntilSalary: Metric,
        val dailyAllowance: Metric,
        val weeklyAllowance: Metric,
        val freeMonthly: Metric,
        val bufferMonths: Metric,
        val netWorth: Metric,
    )

    data class Derived(
        val today: LocalDate,
        val salaryStatus: SalaryStatus,
        val accounts: List<AccountInput>,
        val pockets: List<PocketInput>,
        val budget: BudgetKern.BudgetTotals,
        val debts: List<DebtsKern.DebtDerived>,
        val debtAggregates: DebtsKern.DebtAggregates,
        val nextSalary: LocalDate?,
        val daysUntilSalary: Int?,
        val payments: List<UpcomingPayment>,
        val pendingCents: Long,
        val metrics: DerivedMetrics,
        val split: IncomeSplitValues?,
    )

    fun usableStand(stand: StandInput?, today: LocalDate): StandInput? =
        stand?.takeIf { !it.day.isAfter(today) }

    fun standView(stand: StandInput?, today: LocalDate): Stand? {
        val usable = usableStand(stand, today) ?: return null
        return Stand(
            day = usable.day,
            cents = usable.cents,
            recordedDay = usable.recordedDay,
            ageDays = Freshness.ageInDays(usable.day, today),
            stale = Freshness.isStale(usable.day, today, Freshness.BALANCE_STALE_AFTER_DAYS),
        )
    }

    private fun standSum(
        key: String,
        entries: List<Pair<String, StandInput?>>,
        emptyReason: String,
        today: LocalDate,
        resultLabel: String,
    ): Metric {
        if (entries.isEmpty()) {
            return MetricFactory.unavailable(key, MetricUnit.CENTS, MetricKind.ACTUAL, emptyReason, today)
        }
        val known = entries.mapNotNull { (name, stand) -> usableStand(stand, today)?.let { name to it } }
        val missing = entries.filter { (_, stand) -> usableStand(stand, today) == null }
        val oldest = known.fold<Pair<String, StandInput>, LocalDate?>(null) { acc, (_, s) -> MetricFactory.olderDay(acc, s.day) }
        val listed = known.map { (name, stand) -> MetricFactory.Steps.plus(name, cents = stand.cents, day = stand.day) }

        if (missing.isNotEmpty()) {
            val reason = if (missing.size == 1) {
                "Für einen Eintrag fehlt ein Stand."
            } else {
                "Für ${missing.size} Einträge fehlt ein Stand."
            }
            return MetricFactory.unavailable(
                key = key,
                unit = MetricUnit.CENTS,
                kind = MetricKind.ACTUAL,
                reason = reason,
                today = today,
                steps = listed + missing.map { (name, _) -> MetricFactory.Steps.note("Kein Stand: $name") },
            )
        }

        val total = Money.sumCents(known.map { it.second.cents })
        val stale = oldest != null && Freshness.isStale(oldest, today, Freshness.BALANCE_STALE_AFTER_DAYS)
        return MetricFactory.metric(
            key = key,
            unit = MetricUnit.CENTS,
            kind = MetricKind.ACTUAL,
            today = today,
            value = total,
            status = if (stale) MetricStatus.STALE else MetricStatus.OK,
            reason = if (stale) "Der älteste Stand ist mehr als ${Freshness.BALANCE_STALE_AFTER_DAYS} Tage alt." else null,
            oldestDataDay = oldest,
            steps = listed + MetricFactory.Steps.result(resultLabel, cents = total),
        )
    }

    private fun salaryMissingSteps() = listOf(
        MetricFactory.Steps.note(
            "Ohne Gehaltstag gibt es keinen Zeitraum bis zum Gehalt. Trage den Gehaltstag ein, dann rechnet accura.",
        ),
    )

    fun derive(input: FinanceInput): Derived {
        val today = input.today
        val accounts = input.accounts.filter { it.active }.sortByOrder({ it.order }, { it.id })
        val pockets = input.pockets.filter { it.active }.sortByOrder({ it.order }, { it.id })
        val budget = BudgetKern.budgetTotals(input.budgetItems)
        val debts = DebtsKern.deriveDebts(input.debts, today)
        val debtAggregates = DebtsKern.aggregateDebts(debts, today)

        val accountsTotal = standSum(
            key = "accountsTotal",
            entries = accounts.map { it.name to it.stand },
            emptyReason = "Noch kein Konto erfasst.",
            today = today,
            resultLabel = "Auf den Konten",
        )
        val pocketsTotal = standSum(
            key = "pocketsTotal",
            entries = pockets.map { it.name to it.stand },
            emptyReason = "Noch kein Pocket erfasst.",
            today = today,
            resultLabel = "In den Pockets",
        )

        val nextSalary = CalendarKern.nextSalaryDay(today, input.salaryDay)
        val daysUntilSalary = nextSalary?.let { CalendarKern.diffDays(today, it) }
        val payments = UpcomingKern.upcomingPayments(today, nextSalary, budget.items, debts)
        val pendingCents = Money.sumCents(payments.map { it.cents })

        val pendingPayments = if (nextSalary == null) {
            MetricFactory.unavailable(
                key = "pendingPayments",
                unit = MetricUnit.CENTS,
                kind = MetricKind.PLANNED,
                reason = SALARY_MISSING_REASON,
                today = today,
                steps = salaryMissingSteps(),
            )
        } else {
            MetricFactory.metric(
                key = "pendingPayments",
                unit = MetricUnit.CENTS,
                kind = MetricKind.PLANNED,
                today = today,
                value = pendingCents,
                status = MetricStatus.OK,
                steps = payments.map { MetricFactory.Steps.plus(it.name, cents = it.cents, day = it.dueDay) } +
                    MetricFactory.Steps.result("Fällig bis zum Gehalt", cents = pendingCents),
            )
        }

        val availableUntilSalary = when {
            nextSalary == null -> MetricFactory.unavailable(
                key = "availableUntilSalary",
                unit = MetricUnit.CENTS,
                kind = MetricKind.CALCULATED,
                reason = SALARY_MISSING_REASON,
                today = today,
                steps = salaryMissingSteps(),
            )
            accountsTotal.value == null -> MetricFactory.unavailable(
                key = "availableUntilSalary",
                unit = MetricUnit.CENTS,
                kind = MetricKind.CALCULATED,
                reason = accountsTotal.reason ?: "Kontostände fehlen.",
                today = today,
            )
            else -> {
                val value = accountsTotal.value - pendingCents
                MetricFactory.metric(
                    key = "availableUntilSalary",
                    unit = MetricUnit.CENTS,
                    kind = MetricKind.CALCULATED,
                    today = today,
                    value = value,
                    status = if (accountsTotal.status == MetricStatus.STALE) MetricStatus.STALE else MetricStatus.OK,
                    reason = if (accountsTotal.status == MetricStatus.STALE) "Die Kontostände sind nicht mehr frisch." else null,
                    oldestDataDay = accountsTotal.oldestDataDay,
                    steps = buildList {
                        add(MetricFactory.Steps.start("Auf den Konten", cents = accountsTotal.value))
                        payments.forEach { add(MetricFactory.Steps.minus(it.name, cents = it.cents, day = it.dueDay)) }
                        add(MetricFactory.Steps.note("Nächstes Gehalt", day = nextSalary))
                        add(MetricFactory.Steps.result("Bis Gehalt verfügbar", cents = value))
                    },
                )
            }
        }

        val dailyAllowance = when {
            nextSalary == null -> MetricFactory.unavailable(
                key = "dailyAllowance",
                unit = MetricUnit.CENTS,
                kind = MetricKind.CALCULATED,
                reason = SALARY_MISSING_REASON,
                today = today,
                steps = salaryMissingSteps(),
            )
            availableUntilSalary.value == null -> MetricFactory.unavailable(
                key = "dailyAllowance",
                unit = MetricUnit.CENTS,
                kind = MetricKind.CALCULATED,
                reason = availableUntilSalary.reason ?: "Nicht berechenbar.",
                today = today,
            )
            daysUntilSalary == null || daysUntilSalary < 1 -> MetricFactory.unavailable(
                key = "dailyAllowance",
                unit = MetricUnit.CENTS,
                kind = MetricKind.CALCULATED,
                reason = "Kein Zeitraum bis zum nächsten Gehalt.",
                today = today,
            )
            else -> {
                val value = Money.floorDiv(availableUntilSalary.value, daysUntilSalary.toLong())
                MetricFactory.metric(
                    key = "dailyAllowance",
                    unit = MetricUnit.CENTS,
                    kind = MetricKind.CALCULATED,
                    today = today,
                    value = value,
                    status = availableUntilSalary.status,
                    reason = availableUntilSalary.reason,
                    oldestDataDay = availableUntilSalary.oldestDataDay,
                    steps = listOf(
                        MetricFactory.Steps.start("Bis Gehalt verfügbar", cents = availableUntilSalary.value),
                        MetricFactory.Steps.note("Tage bis zum Gehalt", count = daysUntilSalary),
                        MetricFactory.Steps.result("Pro Tag, abgerundet", cents = value),
                    ),
                )
            }
        }

        val weeklyAllowance = when {
            nextSalary == null -> MetricFactory.unavailable(
                key = "weeklyAllowance",
                unit = MetricUnit.CENTS,
                kind = MetricKind.CALCULATED,
                reason = SALARY_MISSING_REASON,
                today = today,
                steps = salaryMissingSteps(),
            )
            availableUntilSalary.value == null -> MetricFactory.unavailable(
                key = "weeklyAllowance",
                unit = MetricUnit.CENTS,
                kind = MetricKind.CALCULATED,
                reason = availableUntilSalary.reason ?: "Nicht berechenbar.",
                today = today,
            )
            daysUntilSalary == null || daysUntilSalary < 1 -> MetricFactory.unavailable(
                key = "weeklyAllowance",
                unit = MetricUnit.CENTS,
                kind = MetricKind.CALCULATED,
                reason = "Kein Zeitraum bis zum nächsten Gehalt.",
                today = today,
            )
            else -> {
                val breakdown = AllowanceKern.calculate(availableUntilSalary.value, daysUntilSalary)
                val value = breakdown?.weeklyCents ?: 0L
                val resultLabel = when {
                    breakdown?.isNegative == true -> "Kein Spielraum (im Minus)"
                    breakdown?.isPartialWeek == true -> "Restrahmen bis Gehalt (< 7 Tage)"
                    else -> "Pro Woche (7 Tage), abgerundet"
                }
                MetricFactory.metric(
                    key = "weeklyAllowance",
                    unit = MetricUnit.CENTS,
                    kind = MetricKind.CALCULATED,
                    today = today,
                    value = value,
                    status = availableUntilSalary.status,
                    reason = availableUntilSalary.reason,
                    oldestDataDay = availableUntilSalary.oldestDataDay,
                    steps = listOf(
                        MetricFactory.Steps.start("Bis Gehalt verfügbar", cents = availableUntilSalary.value),
                        MetricFactory.Steps.note("Tage bis zum Gehalt", count = daysUntilSalary),
                        MetricFactory.Steps.result(resultLabel, cents = value),
                    ),
                )
            }
        }

        val ratesCents = debtAggregates.monthlyRatesCents
        val freeMonthly = if (input.incomeCents == null) {
            MetricFactory.unavailable(
                key = "freeMonthly",
                unit = MetricUnit.CENTS,
                kind = MetricKind.PLANNED,
                reason = "Das Monatseinkommen fehlt.",
                today = today,
            )
        } else {
            val value = input.incomeCents - budget.plannedCents - ratesCents
            MetricFactory.metric(
                key = "freeMonthly",
                unit = MetricUnit.CENTS,
                kind = MetricKind.PLANNED,
                today = today,
                value = value,
                status = MetricStatus.OK,
                steps = buildList {
                    add(MetricFactory.Steps.start("Monatseinkommen", cents = input.incomeCents))
                    budget.expenseItems.forEach { add(MetricFactory.Steps.minus(it.label, cents = it.monthlyAmountCents)) }
                    debtAggregates.runningDebts.forEach {
                        add(MetricFactory.Steps.minus("Rate ${it.input.lender}", cents = it.input.terms.monthlyPaymentCents))
                    }
                    budget.reserveItems.forEach { add(MetricFactory.Steps.minus("Rücklage ${it.label}", cents = it.monthlyAmountCents)) }
                    add(MetricFactory.Steps.result("Frei im Monat", cents = value))
                },
            )
        }

        val split = if (input.incomeCents == null) {
            null
        } else {
            IncomeSplitValues(
                expensesCents = budget.expensesCents,
                ratesCents = ratesCents,
                reservesCents = budget.reservesCents,
                freeCents = freeMonthly.value ?: 0L,
            )
        }

        val necessaryItems = budget.expenseItems.filter {
            it.necessity == Necessity.ESSENTIAL || it.necessity == Necessity.NECESSARY
        }
        val necessaryCents = Money.sumCents(necessaryItems.map { it.monthlyAmountCents }) + ratesCents
        val bufferMonths = when {
            accountsTotal.value == null -> MetricFactory.unavailable(
                key = "bufferMonths",
                unit = MetricUnit.MONTHS_X100,
                kind = MetricKind.CALCULATED,
                reason = accountsTotal.reason ?: "Kontostände fehlen.",
                today = today,
            )
            necessaryCents <= 0L -> MetricFactory.unavailable(
                key = "bufferMonths",
                unit = MetricUnit.MONTHS_X100,
                kind = MetricKind.CALCULATED,
                reason = "Keine notwendigen Kosten erfasst.",
                today = today,
            )
            else -> {
                val value = Money.floorMulDiv(accountsTotal.value, 100L, necessaryCents)
                MetricFactory.metric(
                    key = "bufferMonths",
                    unit = MetricUnit.MONTHS_X100,
                    kind = MetricKind.CALCULATED,
                    today = today,
                    value = value,
                    status = if (accountsTotal.status == MetricStatus.STALE) MetricStatus.STALE else MetricStatus.OK,
                    reason = if (accountsTotal.status == MetricStatus.STALE) "Die Kontostände sind nicht mehr frisch." else null,
                    oldestDataDay = accountsTotal.oldestDataDay,
                    steps = buildList {
                        add(MetricFactory.Steps.start("Auf den Konten", cents = accountsTotal.value))
                        necessaryItems.forEach { add(MetricFactory.Steps.note(it.label, cents = it.monthlyAmountCents)) }
                        debtAggregates.runningDebts.forEach {
                            add(MetricFactory.Steps.note("Rate ${it.input.lender}", cents = it.input.terms.monthlyPaymentCents))
                        }
                        add(MetricFactory.Steps.note("Notwendige Kosten pro Monat", cents = necessaryCents))
                        add(MetricFactory.Steps.result("Monate (mal 100), abgerundet", count = value.toInt()))
                    },
                )
            }
        }

        // Nettovermögen beruht auf der geschätzten Ablöse-Obergrenze -> Kind ESTIMATED (Audit 20.10.).
        val netWorth = when {
            accountsTotal.value == null -> MetricFactory.unavailable(
                key = "netWorth",
                unit = MetricUnit.CENTS,
                kind = MetricKind.ESTIMATED,
                reason = accountsTotal.reason ?: "Kontostände fehlen.",
                today = today,
            )
            debtAggregates.payoffMax.value == null -> MetricFactory.unavailable(
                key = "netWorth",
                unit = MetricUnit.CENTS,
                kind = MetricKind.ESTIMATED,
                reason = debtAggregates.payoffMax.reason ?: "Schulden nicht berechenbar.",
                today = today,
            )
            else -> {
                val value = accountsTotal.value - debtAggregates.payoffMax.value
                val stale = accountsTotal.status == MetricStatus.STALE || debtAggregates.payoffMax.status == MetricStatus.STALE
                MetricFactory.metric(
                    key = "netWorth",
                    unit = MetricUnit.CENTS,
                    kind = MetricKind.ESTIMATED,
                    today = today,
                    value = value,
                    status = if (stale) MetricStatus.STALE else MetricStatus.OK,
                    reason = if (stale) "Ein Stand hinter der Zahl ist nicht mehr frisch." else null,
                    oldestDataDay = MetricFactory.olderDay(accountsTotal.oldestDataDay, debtAggregates.payoffMax.oldestDataDay),
                    steps = listOf(
                        MetricFactory.Steps.start("Auf den Konten", cents = accountsTotal.value),
                        MetricFactory.Steps.minus("Ablösesumme höchstens", cents = debtAggregates.payoffMax.value),
                        MetricFactory.Steps.result("Nettovermögen (geschätzt)", cents = value),
                    ),
                )
            }
        }

        return Derived(
            today = today,
            salaryStatus = if (nextSalary == null) SalaryStatus.MISSING else SalaryStatus.SET,
            accounts = accounts,
            pockets = pockets,
            budget = budget,
            debts = debts,
            debtAggregates = debtAggregates,
            nextSalary = nextSalary,
            daysUntilSalary = daysUntilSalary,
            payments = payments,
            pendingCents = pendingCents,
            metrics = DerivedMetrics(
                accountsTotal = accountsTotal,
                pocketsTotal = pocketsTotal,
                pendingPayments = pendingPayments,
                availableUntilSalary = availableUntilSalary,
                dailyAllowance = dailyAllowance,
                weeklyAllowance = weeklyAllowance,
                freeMonthly = freeMonthly,
                bufferMonths = bufferMonths,
                netWorth = netWorth,
            ),
            split = split,
        )
    }
}
