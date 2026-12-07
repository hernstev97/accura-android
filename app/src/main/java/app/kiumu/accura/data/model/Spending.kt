@file:UseSerializers(CalendarDaySerializer::class, CalendarMonthSerializer::class)

package app.kiumu.accura.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

@Serializable
enum class TransactionDirection {
    @SerialName("EXPENSE") EXPENSE,
    @SerialName("INCOME") INCOME,
}

@Serializable
enum class TransactionSource {
    @SerialName("MANUAL") MANUAL,
    @SerialName("REVOLUT_PUSH") REVOLUT_PUSH,
    @SerialName("CSV") CSV,
}

@Serializable
enum class TransactionStatus {
    @SerialName("DRAFT") DRAFT,
    @SerialName("CONFIRMED") CONFIRMED,
    @SerialName("DISMISSED") DISMISSED,
}

@Serializable
data class TransactionView(
    val id: String,
    val amountCents: Long,
    val direction: TransactionDirection,
    val merchant: String,
    val category: String,
    val day: CalendarDay,
    val timestampMillis: Long,
    val source: TransactionSource,
    val status: TransactionStatus,
    val dedupeHash: String,
    val accountId: String? = null,
    val note: String? = null,
)

@Serializable
data class MerchantRuleView(
    val merchantPattern: String,
    val category: String,
    val direction: TransactionDirection,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class SpendingCategoryShare(
    val category: String,
    val spentCents: Long,
    /** Fertige ganze Prozent der Monatsausgaben (auf 100 % ausgeglichen, größter Rest). */
    val sharePercent: Int,
    /** Geplantes Monatsbudget dieser Kategorie, falls aktive Budgetposten existieren. */
    val budgetCents: Long? = null,
    /** `budgetCents - spentCents` (negativ bei Budgetüberschreitung). */
    val remainingBudgetCents: Long? = null,
    /** Auslastung des Kategorie-Budgets in ganzen Prozent. */
    val budgetUsagePercent: Int? = null,
    /** Auslastung in Basispunkten (10.000 = 100 %) als Darstellungsbasis. */
    val budgetUsageBps: Int? = null,
    val overBudget: Boolean = false,
)

@Serializable
data class CategoryBudgetComparison(
    val category: String,
    val budgetCents: Long,
    val spentCents: Long,
    val remainingCents: Long,
    val usagePercent: Int,
    val usageBps: Int,
    val overBudget: Boolean,
    val isGroceries: Boolean = false,
)

@Serializable
data class DailySpendingPoint(
    val day: CalendarDay,
    val expensesCents: Long,
    val incomeCents: Long,
    val cumulativeExpensesCents: Long,
)

@Serializable
data class WeeklySpendingPoint(
    val weekIndex: Int,
    val startDay: CalendarDay,
    val endDay: CalendarDay,
    val expensesCents: Long,
    val incomeCents: Long,
)

@Serializable
data class SpendingModel(
    val today: CalendarDay,
    val selectedMonth: CalendarMonth,
    val availableMonths: List<CalendarMonth>,
    val isEmpty: Boolean,
    val confirmedExpensesCents: Long,
    val confirmedIncomeCents: Long,
    val netCashflowCents: Long,
    val draftCount: Int,
    val drafts: List<TransactionView>,
    val categories: List<SpendingCategoryShare>,
    val budgetComparisons: List<CategoryBudgetComparison>,
    val dailySeries: List<DailySpendingPoint>,
    val weeklyTotals: List<WeeklySpendingPoint>,
    val transactions: List<TransactionView>,
    val dismissedTransactions: List<TransactionView> = emptyList(),
)
