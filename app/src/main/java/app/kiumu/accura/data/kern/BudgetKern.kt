package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.Necessity

object BudgetKern {

    data class NecessityTotal(
        val necessity: Necessity,
        val totalCents: Long,
    )

    data class CategoryTotal(
        val category: String,
        val totalCents: Long,
    )

    data class BudgetTotals(
        val items: List<BudgetItemInput>,
        val expenseItems: List<BudgetItemInput>,
        val reserveItems: List<BudgetItemInput>,
        val expensesCents: Long,
        val reservesCents: Long,
        val plannedCents: Long,
        val byNecessity: List<NecessityTotal>,
        val byCategory: List<CategoryTotal>,
    )

    fun budgetTotals(all: List<BudgetItemInput>): BudgetTotals {
        val items = all.filter { it.active }.sortByOrder({ it.order }, { it.id })
        val expenseItems = items.filter { it.kind == BudgetKind.EXPENSE }
        val reserveItems = items.filter { it.kind == BudgetKind.RESERVE }
        val expensesCents = Money.sumCents(expenseItems.map { it.monthlyAmountCents })
        val reservesCents = Money.sumCents(reserveItems.map { it.monthlyAmountCents })

        val byNecessity = Necessity.entries.map { necessity ->
            NecessityTotal(
                necessity = necessity,
                totalCents = Money.sumCents(items.filter { it.necessity == necessity }.map { it.monthlyAmountCents }),
            )
        }

        val categories = linkedMapOf<String, Long>()
        for (item in items) {
            categories[item.category] = (categories[item.category] ?: 0L) + item.monthlyAmountCents
        }
        val byCategory = categories.entries
            .map { CategoryTotal(it.key, it.value) }
            .sortedWith(compareByDescending<CategoryTotal> { it.totalCents }.thenBy { it.category })

        return BudgetTotals(
            items = items,
            expenseItems = expenseItems,
            reserveItems = reserveItems,
            expensesCents = expensesCents,
            reservesCents = reservesCents,
            plannedCents = expensesCents + reservesCents,
            byNecessity = byNecessity,
            byCategory = byCategory,
        )
    }
}
