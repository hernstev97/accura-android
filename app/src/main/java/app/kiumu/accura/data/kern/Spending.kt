package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.CategoryBudgetComparison
import app.kiumu.accura.data.model.CategoryMonthlyDelta
import app.kiumu.accura.data.model.DailySpendingPoint
import app.kiumu.accura.data.model.MerchantRuleView
import app.kiumu.accura.data.model.MonthlyComparison
import app.kiumu.accura.data.model.SpendingCategoryShare
import app.kiumu.accura.data.model.SpendingModel
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionSource
import app.kiumu.accura.data.model.TransactionStatus
import app.kiumu.accura.data.model.TransactionView
import app.kiumu.accura.data.model.WeeklySpendingPoint
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Reiner Rechenkern für tägliche Ausgaben & Eingänge: Cent-genaue Monatssummen,
 * Kategorie-Anteile in ganzen Prozent, Budget-vs.-Ist-Abgleich und Monatsverlauf.
 */
object SpendingKern {

    object Categories {
        const val GROCERIES = "Lebensmittel"
        const val DINING_OUT = "Essen gehen"
        const val TRANSPORT = "Transport"
        const val HOUSING = "Wohnen"
        const val LEISURE = "Freizeit"
        const val SUBSCRIPTIONS = "Abos"
        const val HEALTH = "Gesundheit"
        const val INCOME = "Einkommen"
        const val OTHER = "Sonstiges"

        val ALL: List<String> = listOf(
            GROCERIES,
            DINING_OUT,
            TRANSPORT,
            HOUSING,
            LEISURE,
            SUBSCRIPTIONS,
            HEALTH,
            INCOME,
            OTHER,
        )

        val EXPENSE_DEFAULTS: List<String> = listOf(
            GROCERIES,
            DINING_OUT,
            TRANSPORT,
            HOUSING,
            LEISURE,
            SUBSCRIPTIONS,
            HEALTH,
            OTHER,
        )
    }

    data class TransactionInput(
        val id: String,
        val amountCents: Long,
        val direction: TransactionDirection,
        val merchant: String,
        val category: String,
        val day: LocalDate,
        val timestampMillis: Long,
        val source: TransactionSource,
        val status: TransactionStatus,
        val dedupeHash: String,
        val accountId: String? = null,
        val note: String? = null,
    )

    data class MerchantRuleInput(
        val merchantPattern: String,
        val category: String,
        val direction: TransactionDirection,
        val updatedAtEpochMs: Long = 0L,
    )

    data class SpendingInput(
        val today: LocalDate,
        val selectedMonth: YearMonth,
        val transactions: List<TransactionInput>,
        val budgetItems: List<BudgetItemInput>,
    )

    private val whitespaceRegex = Regex("""\s+""")

    fun normalizeMerchantPattern(raw: String): String =
        raw.trim()
            .replace(whitespaceRegex, " ")
            .lowercase(Locale.GERMAN)
            .trimEnd('.', ',', ';', ':', '-', '·')
            .trim()

    fun findMatchingRule(merchant: String, rules: List<MerchantRuleInput>): MerchantRuleInput? {
        val normalized = normalizeMerchantPattern(merchant)
        if (normalized.isEmpty()) return null
        val exact = rules.firstOrNull { it.merchantPattern == normalized }
        if (exact != null) return exact
        return rules
            .filter { it.merchantPattern.isNotEmpty() && normalized.contains(it.merchantPattern) }
            .maxWithOrNull(compareBy<MerchantRuleInput> { it.merchantPattern.length }.thenBy { it.updatedAtEpochMs })
    }

    fun suggestCategoryForNotification(
        merchant: String,
        direction: TransactionDirection,
        rules: List<MerchantRuleInput>,
    ): String {
        val rule = findMatchingRule(merchant, rules.filter { it.direction == direction })
        if (rule != null) {
            return rule.category
        }
        return if (direction == TransactionDirection.INCOME) Categories.INCOME else Categories.OTHER
    }

    private fun categoryMatchKey(raw: String): String {
        val key = raw.trim().lowercase(Locale.GERMAN)
        return when (key) {
            "abo", "abos" -> "abos"
            "mobilität", "transport" -> "transport"
            else -> key
        }
    }

    fun buildSpending(input: SpendingInput): SpendingModel {
        val month = input.selectedMonth
        val sortedAll = input.transactions.sortedWith(
            compareByDescending<TransactionInput> { it.day }
                .thenByDescending { it.timestampMillis }
                .thenBy { it.id },
        )

        val drafts = sortedAll
            .filter { it.status == TransactionStatus.DRAFT }
            .sortedWith(
                compareByDescending<TransactionInput> { it.timestampMillis }
                    .thenByDescending { it.day }
                    .thenBy { it.id },
            )
            .map { it.toView() }

        val confirmedInMonth = sortedAll.filter {
            it.status == TransactionStatus.CONFIRMED && YearMonth.from(it.day) == month
        }

        val dismissedInMonth = sortedAll.filter {
            it.status == TransactionStatus.DISMISSED && YearMonth.from(it.day) == month
        }.map { it.toView() }

        val expensesInMonth = confirmedInMonth.filter { it.direction == TransactionDirection.EXPENSE }
        val incomeInMonth = confirmedInMonth.filter { it.direction == TransactionDirection.INCOME }

        val confirmedExpensesCents = Money.sumCents(expensesInMonth.map { it.amountCents })
        val confirmedIncomeCents = Money.sumCents(incomeInMonth.map { it.amountCents })
        val netCashflowCents = confirmedIncomeCents - confirmedExpensesCents

        // Aktive Budget-Ausgaben je Kategorie bündeln (für Budget-vs.-Ist)
        val activeExpenseBudgets = input.budgetItems.filter { it.active && it.kind == BudgetKind.EXPENSE }
        data class BudgetBucket(
            val displayCategory: String,
            val budgetCents: Long,
        )
        val budgetByKey = linkedMapOf<String, BudgetBucket>()
        for (item in activeExpenseBudgets) {
            val key = categoryMatchKey(item.category)
            val prev = budgetByKey[key]
            val display = if (prev != null) prev.displayCategory else item.category.trim()
            budgetByKey[key] = BudgetBucket(
                displayCategory = display,
                budgetCents = Money.addCents(prev?.budgetCents ?: 0L, item.monthlyAmountCents),
            )
        }

        val spentByKey = linkedMapOf<String, Long>()
        val categoryBuckets = linkedMapOf<String, Pair<String, Long>>()
        for (tx in expensesInMonth) {
            val key = categoryMatchKey(tx.category)
            spentByKey[key] = Money.addCents(spentByKey[key] ?: 0L, tx.amountCents)
            val rawName = tx.category.trim().ifEmpty { Categories.OTHER }
            val catKey = rawName.lowercase(Locale.GERMAN)
            val prev = categoryBuckets[catKey]
            val display = when {
                prev == null -> rawName
                prev.first == prev.first.lowercase(Locale.GERMAN) && rawName != rawName.lowercase(Locale.GERMAN) -> rawName
                else -> prev.first
            }
            categoryBuckets[catKey] = display to Money.addCents(prev?.second ?: 0L, tx.amountCents)
        }

        val sortedCategories = categoryBuckets.values
            .sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })

        val categoryWholePercents = if (confirmedExpensesCents > 0L && sortedCategories.isNotEmpty()) {
            Money.splitWholePercent(sortedCategories.map { it.second }, confirmedExpensesCents)
        } else {
            sortedCategories.map { 0 }
        }

        val categories = sortedCategories.mapIndexed { index, (catName, spent) ->
            val budget = budgetByKey[categoryMatchKey(catName)]?.budgetCents
            val remaining = budget?.let { it - spent }
            val usagePercent = if (budget != null && budget > 0L) {
                Money.mulDivRound(spent, 100L, budget).toInt()
            } else {
                null
            }
            val usageBps = budget?.let { Money.ratioBps(spent, it) }
            SpendingCategoryShare(
                category = catName,
                spentCents = spent,
                sharePercent = categoryWholePercents[index] ?: 0,
                budgetCents = budget,
                remainingBudgetCents = remaining,
                budgetUsagePercent = usagePercent,
                budgetUsageBps = usageBps,
                overBudget = budget != null && spent > budget,
            )
        }

        val groceriesKey = categoryMatchKey(Categories.GROCERIES)
        val budgetComparisons = budgetByKey.entries
            .filter { it.value.budgetCents > 0L }
            .map { (key, bucket) ->
                val spent = spentByKey[key] ?: 0L
                val budgetCents = bucket.budgetCents
                val usagePercent = Money.mulDivRound(spent, 100L, budgetCents).toInt()
                val usageBps = Money.ratioBps(spent, budgetCents) ?: 0
                CategoryBudgetComparison(
                    category = bucket.displayCategory,
                    budgetCents = budgetCents,
                    spentCents = spent,
                    remainingCents = budgetCents - spent,
                    usagePercent = usagePercent,
                    usageBps = usageBps,
                    overBudget = spent > budgetCents,
                    isGroceries = key == groceriesKey,
                )
            }
            .sortedWith(
                compareByDescending<CategoryBudgetComparison> { it.isGroceries }
                    .thenByDescending { it.spentCents }
                    .thenByDescending { it.budgetCents }
                    .thenBy { it.category },
            )

        val currentMonth = YearMonth.from(input.today)
        val firstDay = month.atDay(1)
        val latestConfirmedDayInMonth = confirmedInMonth.maxOfOrNull { it.day }
        val seriesEndDay = when {
            month == currentMonth -> maxOf(input.today, latestConfirmedDayInMonth ?: input.today)
            month.isBefore(currentMonth) -> month.atEndOfMonth()
            else -> latestConfirmedDayInMonth ?: month.atDay(1)
        }

        val dailyExpenses = confirmedInMonth
            .filter { it.direction == TransactionDirection.EXPENSE }
            .groupBy { it.day }
            .mapValues { (_, list) -> Money.sumCents(list.map { it.amountCents }) }
        val dailyIncome = confirmedInMonth
            .filter { it.direction == TransactionDirection.INCOME }
            .groupBy { it.day }
            .mapValues { (_, list) -> Money.sumCents(list.map { it.amountCents }) }

        var cumulative = 0L
        val dailySeries = buildList {
            var cursor = firstDay
            while (!cursor.isAfter(seriesEndDay)) {
                val exp = dailyExpenses[cursor] ?: 0L
                val inc = dailyIncome[cursor] ?: 0L
                cumulative = Money.addCents(cumulative, exp)
                add(
                    DailySpendingPoint(
                        day = cursor,
                        expensesCents = exp,
                        incomeCents = inc,
                        cumulativeExpensesCents = cumulative,
                    ),
                )
                cursor = cursor.plusDays(1)
            }
        }

        val weeklyTotals = buildWeeklyTotals(
            month = month,
            endDay = seriesEndDay,
            dailyExpenses = dailyExpenses,
            dailyIncome = dailyIncome,
        )

        val availableMonths = (
            sortedAll.filter { it.status == TransactionStatus.CONFIRMED }
                .map { YearMonth.from(it.day) } + currentMonth + month
            ).distinct().sortedDescending()

        val hasAnyTransactions = sortedAll.any { it.status != TransactionStatus.DISMISSED }

        val confirmedAll = sortedAll.filter { it.status == TransactionStatus.CONFIRMED }
        val monthlyComparison = buildMonthlyComparison(
            month = month,
            confirmedAll = confirmedAll,
            currentExpensesCents = confirmedExpensesCents,
            currentIncomeCents = confirmedIncomeCents,
        )

        return SpendingModel(
            today = input.today,
            selectedMonth = month,
            availableMonths = availableMonths,
            isEmpty = !hasAnyTransactions,
            confirmedExpensesCents = confirmedExpensesCents,
            confirmedIncomeCents = confirmedIncomeCents,
            netCashflowCents = netCashflowCents,
            draftCount = drafts.size,
            drafts = drafts,
            categories = categories,
            budgetComparisons = budgetComparisons,
            dailySeries = dailySeries,
            weeklyTotals = weeklyTotals,
            transactions = confirmedInMonth.map { it.toView() },
            dismissedTransactions = dismissedInMonth,
            monthlyComparison = monthlyComparison,
        )
    }

    /**
     * Ganze Prozent-Differenz `round((current - baseline) * 100 / baseline)`.
     * Liefert `null`, wenn [baselineCents] <= 0 (keine Division durch 0, keine erfundenen Prozente).
     */
    fun percentDelta(currentCents: Long, baselineCents: Long): Int? =
        if (baselineCents > 0L) Money.mulDivRound(currentCents - baselineCents, 100L, baselineCents).toInt() else null

    private fun buildMonthlyComparison(
        month: YearMonth,
        confirmedAll: List<TransactionInput>,
        currentExpensesCents: Long,
        currentIncomeCents: Long,
    ): MonthlyComparison? {
        val prevMonth = month.minusMonths(1)
        val threePrevMonths = listOf(month.minusMonths(1), month.minusMonths(2), month.minusMonths(3))
        val byMonth = confirmedAll.groupBy { YearMonth.from(it.day) }

        val prevTxs = byMonth[prevMonth].orEmpty()
        val hasPrevData = prevTxs.isNotEmpty()
        val sampleMonths = threePrevMonths.filter { byMonth[it].orEmpty().isNotEmpty() }
        val sampleCount = sampleMonths.size

        if (!hasPrevData && sampleCount == 0) return null

        val prevExpenses = Money.sumCents(prevTxs.filter { it.direction == TransactionDirection.EXPENSE }.map { it.amountCents })
        val prevIncome = Money.sumCents(prevTxs.filter { it.direction == TransactionDirection.INCOME }.map { it.amountCents })

        val sampleExpensesSum = Money.sumCents(
            sampleMonths.flatMap { byMonth[it].orEmpty() }
                .filter { it.direction == TransactionDirection.EXPENSE }
                .map { it.amountCents },
        )
        val sampleIncomeSum = Money.sumCents(
            sampleMonths.flatMap { byMonth[it].orEmpty() }
                .filter { it.direction == TransactionDirection.INCOME }
                .map { it.amountCents },
        )

        val avgExpenses = if (sampleCount > 0) Money.mulDivRound(sampleExpensesSum, 1L, sampleCount.toLong()) else null
        val avgIncome = if (sampleCount > 0) Money.mulDivRound(sampleIncomeSum, 1L, sampleCount.toLong()) else null

        val displayByKey = linkedMapOf<String, String>()
        fun registerCategory(raw: String): String {
            val clean = raw.trim().ifEmpty { Categories.OTHER }
            val key = categoryMatchKey(clean)
            val prev = displayByKey[key]
            if (prev == null || (prev == prev.lowercase(Locale.GERMAN) && clean != clean.lowercase(Locale.GERMAN))) {
                displayByKey[key] = clean
            }
            return key
        }

        fun sumCategories(txs: List<TransactionInput>): Map<String, Long> {
            val sums = linkedMapOf<String, Long>()
            for (tx in txs) {
                if (tx.direction != TransactionDirection.EXPENSE) continue
                val key = registerCategory(tx.category)
                sums[key] = Money.addCents(sums[key] ?: 0L, tx.amountCents)
            }
            return sums
        }

        val currentByKey = sumCategories(byMonth[month].orEmpty())
        val prevByKey = if (hasPrevData) sumCategories(prevTxs) else emptyMap()
        val sampleByKey = if (sampleCount > 0) {
            sumCategories(sampleMonths.flatMap { byMonth[it].orEmpty() })
        } else {
            emptyMap()
        }

        val groceriesKey = categoryMatchKey(Categories.GROCERIES)
        val categoryDeltas = displayByKey.entries.map { (key, displayName) ->
            val current = currentByKey[key] ?: 0L
            val previous = if (hasPrevData) (prevByKey[key] ?: 0L) else null
            val deltaPrev = previous?.let { current - it }
            val deltaPrevPct = previous?.let { percentDelta(current, it) }

            val avg = if (sampleCount > 0) {
                Money.mulDivRound(sampleByKey[key] ?: 0L, 1L, sampleCount.toLong())
            } else {
                null
            }
            val deltaAvg = avg?.let { current - it }
            val deltaAvgPct = avg?.let { percentDelta(current, it) }

            CategoryMonthlyDelta(
                category = displayName,
                currentCents = current,
                previousMonthCents = previous,
                deltaVsPreviousCents = deltaPrev,
                deltaVsPreviousPercent = deltaPrevPct,
                threeMonthAvgCents = avg,
                deltaVsThreeMonthAvgCents = deltaAvg,
                deltaVsThreeMonthAvgPercent = deltaAvgPct,
                isGroceries = key == groceriesKey,
            )
        }.sortedWith(
            compareByDescending<CategoryMonthlyDelta> { it.isGroceries }
                .thenByDescending { maxOf(it.currentCents, it.previousMonthCents ?: 0L, it.threeMonthAvgCents ?: 0L) }
                .thenBy { it.category },
        )

        return MonthlyComparison(
            previousMonth = prevMonth,
            hasPreviousMonthData = hasPrevData,
            previousExpensesCents = prevExpenses,
            expensesDeltaVsPreviousCents = if (hasPrevData) currentExpensesCents - prevExpenses else null,
            expensesDeltaVsPreviousPercent = if (hasPrevData) percentDelta(currentExpensesCents, prevExpenses) else null,
            previousIncomeCents = prevIncome,
            incomeDeltaVsPreviousCents = if (hasPrevData) currentIncomeCents - prevIncome else null,
            incomeDeltaVsPreviousPercent = if (hasPrevData) percentDelta(currentIncomeCents, prevIncome) else null,
            threeMonthSampleCount = sampleCount,
            threeMonthAvgExpensesCents = avgExpenses,
            expensesDeltaVsThreeMonthAvgCents = avgExpenses?.let { currentExpensesCents - it },
            expensesDeltaVsThreeMonthAvgPercent = avgExpenses?.let { percentDelta(currentExpensesCents, it) },
            threeMonthAvgIncomeCents = avgIncome,
            incomeDeltaVsThreeMonthAvgCents = avgIncome?.let { currentIncomeCents - it },
            incomeDeltaVsThreeMonthAvgPercent = avgIncome?.let { percentDelta(currentIncomeCents, it) },
            categories = categoryDeltas,
        )
    }

    private fun buildWeeklyTotals(
        month: YearMonth,
        endDay: LocalDate,
        dailyExpenses: Map<LocalDate, Long>,
        dailyIncome: Map<LocalDate, Long>,
    ): List<WeeklySpendingPoint> {
        val monthStart = month.atDay(1)
        if (endDay.isBefore(monthStart)) return emptyList()
        val result = mutableListOf<WeeklySpendingPoint>()
        var weekStart = monthStart
        var weekIndex = 1
        while (!weekStart.isAfter(endDay)) {
            val daysToSunday = DayOfWeek.SUNDAY.value - weekStart.dayOfWeek.value
            val rawWeekEnd = weekStart.plusDays(daysToSunday.toLong())
            val weekEnd = if (rawWeekEnd.isAfter(endDay)) endDay else rawWeekEnd

            var exp = 0L
            var inc = 0L
            var d = weekStart
            while (!d.isAfter(weekEnd)) {
                exp = Money.addCents(exp, dailyExpenses[d] ?: 0L)
                inc = Money.addCents(inc, dailyIncome[d] ?: 0L)
                d = d.plusDays(1)
            }
            result += WeeklySpendingPoint(
                weekIndex = weekIndex,
                startDay = weekStart,
                endDay = weekEnd,
                expensesCents = exp,
                incomeCents = inc,
            )
            weekStart = weekEnd.plusDays(1)
            weekIndex++
        }
        return result
    }

    private fun TransactionInput.toView(): TransactionView = TransactionView(
        id = id,
        amountCents = amountCents,
        direction = direction,
        merchant = merchant,
        category = category,
        day = day,
        timestampMillis = timestampMillis,
        source = source,
        status = status,
        dedupeHash = dedupeHash,
        accountId = accountId,
        note = note,
    )
}
