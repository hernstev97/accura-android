package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.Necessity
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionSource
import app.kiumu.accura.data.model.TransactionStatus
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpendingKernTest {

    private fun tx(
        id: String,
        amountCents: Long,
        direction: TransactionDirection = TransactionDirection.EXPENSE,
        merchant: String = "Händler",
        category: String = SpendingKern.Categories.GROCERIES,
        day: LocalDate = LocalDate.of(2026, 8, 8),
        status: TransactionStatus = TransactionStatus.CONFIRMED,
    ) = SpendingKern.TransactionInput(
        id = id,
        amountCents = amountCents,
        direction = direction,
        merchant = merchant,
        category = category,
        day = day,
        timestampMillis = 1_786_183_200_000L,
        source = TransactionSource.REVOLUT_PUSH,
        status = status,
        dedupeHash = "hash-$id",
    )

    private fun budgetItem(
        id: String,
        category: String,
        monthlyAmountCents: Long,
        kind: BudgetKind = BudgetKind.EXPENSE,
    ) = BudgetItemInput(
        id = id,
        label = category,
        monthlyAmountCents = monthlyAmountCents,
        necessity = Necessity.ESSENTIAL,
        kind = kind,
        category = category,
        dueDay = null,
        contractType = null,
        contractEndDay = null,
        noticePeriodDays = null,
        noticePeriodMonths = null,
        waivedHintFingerprint = null,
        order = 1,
        active = true,
    )

    @Test
    fun `Monatssummen Kategorie-Prozente auf 100 und Entwurfszaehler stimmen exakt`() {
        val today = LocalDate.of(2026, 8, 8)
        val model = SpendingKern.buildSpending(
            SpendingKern.SpendingInput(
                today = today,
                selectedMonth = YearMonth.of(2026, 8),
                transactions = listOf(
                    tx("1", 10_000L, category = "Lebensmittel", day = LocalDate.of(2026, 8, 2)),
                    tx("2", 5_000L, category = "Transport", day = LocalDate.of(2026, 8, 4)),
                    tx("3", 5_000L, category = "Freizeit", day = LocalDate.of(2026, 8, 5)),
                    tx("4", 25_000L, direction = TransactionDirection.INCOME, category = "Einkommen", day = LocalDate.of(2026, 8, 3)),
                    // Entwurf zaehlt als Entwurf, nicht als bestaetigte Ausgabe
                    tx("5", 9_999L, status = TransactionStatus.DRAFT, day = LocalDate.of(2026, 8, 8)),
                    // Verworfener Eintrag zaehlt nicht
                    tx("6", 8_888L, status = TransactionStatus.DISMISSED, day = LocalDate.of(2026, 8, 6)),
                    // Vormonat zaehlt nicht in August
                    tx("7", 3_333L, day = LocalDate.of(2026, 7, 31)),
                ),
                budgetItems = emptyList(),
            ),
        )

        assertFalse(model.isEmpty)
        assertEquals(20_000L, model.confirmedExpensesCents)
        assertEquals(25_000L, model.confirmedIncomeCents)
        assertEquals(5_000L, model.netCashflowCents)
        assertEquals(1, model.draftCount)
        assertEquals(100, model.categories.sumOf { it.sharePercent })
        assertEquals(listOf("Lebensmittel", "Freizeit", "Transport"), model.categories.map { it.category })
        assertEquals(listOf(50, 25, 25), model.categories.map { it.sharePercent })
        assertEquals(listOf(YearMonth.of(2026, 8), YearMonth.of(2026, 7)), model.availableMonths)
    }

    @Test
    fun `Budget vs Ist vergleicht Lebensmittel hervorhebend und erkennt Ueberschreitung`() {
        val today = LocalDate.of(2026, 8, 8)
        val model = SpendingKern.buildSpending(
            SpendingKern.SpendingInput(
                today = today,
                selectedMonth = YearMonth.of(2026, 8),
                transactions = listOf(
                    tx("1", 18_540L, category = "Lebensmittel"),
                    tx("2", 12_000L, category = "Freizeit"),
                ),
                budgetItems = listOf(
                    budgetItem("b1", "Lebensmittel", 50_000L),
                    budgetItem("b2", "Freizeit", 10_000L),
                    // Ruecklagen zaehlen nicht als Ausgaben-Budget
                    budgetItem("b3", "Rücklage", 30_000L, kind = BudgetKind.RESERVE),
                ),
            ),
        )

        assertEquals(2, model.budgetComparisons.size)
        val groceries = model.budgetComparisons.first()
        assertTrue(groceries.isGroceries)
        assertEquals("Lebensmittel", groceries.category)
        assertEquals(18_540L, groceries.spentCents)
        assertEquals(50_000L, groceries.budgetCents)
        assertEquals(31_460L, groceries.remainingCents)
        assertEquals(37, groceries.usagePercent)
        assertFalse(groceries.overBudget)

        val leisure = model.budgetComparisons[1]
        assertFalse(leisure.isGroceries)
        assertEquals(12_000L, leisure.spentCents)
        assertEquals(-2_000L, leisure.remainingCents)
        assertEquals(120, leisure.usagePercent)
        assertTrue(leisure.overBudget)
    }

    @Test
    fun `Monatswechsel Schaltjahr und Tagesverlauf bleiben exakt`() {
        val leapToday = LocalDate.of(2028, 2, 29)
        val model = SpendingKern.buildSpending(
            SpendingKern.SpendingInput(
                today = leapToday,
                selectedMonth = YearMonth.of(2028, 2),
                transactions = listOf(
                    tx("1", 1_000L, day = LocalDate.of(2028, 2, 1)),
                    tx("2", 2_500L, day = LocalDate.of(2028, 2, 29)),
                ),
                budgetItems = emptyList(),
            ),
        )

        assertEquals(29, model.dailySeries.size)
        assertEquals(1_000L, model.dailySeries.first().cumulativeExpensesCents)
        assertEquals(3_500L, model.dailySeries.last().cumulativeExpensesCents)
        assertEquals(3_500L, model.weeklyTotals.sumOf { it.expensesCents })
        assertEquals(LocalDate.of(2028, 2, 29), model.weeklyTotals.last().endDay)
    }

    @Test
    fun `Haendler-Regeln normalisieren Muster und waehlen laengsten Treffer`() {
        val rules = listOf(
            SpendingKern.MerchantRuleInput("rewe", "Lebensmittel", TransactionDirection.EXPENSE, 1L),
            SpendingKern.MerchantRuleInput("rewe to go", "Essen gehen", TransactionDirection.EXPENSE, 2L),
        )
        assertEquals(
            "Essen gehen",
            SpendingKern.suggestCategoryForNotification("REWE To Go  Hauptbahnhof", TransactionDirection.EXPENSE, rules),
        )
        assertEquals(
            "Lebensmittel",
            SpendingKern.suggestCategoryForNotification("REWE Markt 42", TransactionDirection.EXPENSE, rules),
        )
        // Bei Eingang ohne passende Einnahme-Regel wird Einkommen vorgeschlagen
        assertEquals(
            "Einkommen",
            SpendingKern.suggestCategoryForNotification("REWE", TransactionDirection.INCOME, rules),
        )
        // Eine reine INCOME-Regel darf nicht auf EXPENSE angewendet werden
        val incomeOnlyRule = listOf(
            SpendingKern.MerchantRuleInput("markt", "Einkommen", TransactionDirection.INCOME, 3L),
        )
        assertEquals(
            "Sonstiges",
            SpendingKern.suggestCategoryForNotification("Markt", TransactionDirection.EXPENSE, incomeOnlyRule),
        )
    }

    @Test
    fun `Kategorien werden case-insensitiv zusammengefasst`() {
        val today = LocalDate.of(2026, 8, 8)
        val model = SpendingKern.buildSpending(
            SpendingKern.SpendingInput(
                today = today,
                selectedMonth = YearMonth.of(2026, 8),
                transactions = listOf(
                    tx("1", 1_000L, category = "lebensmittel"),
                    tx("2", 2_000L, category = "Lebensmittel"),
                    tx("3", 1_000L, category = "Freizeit"),
                ),
                budgetItems = emptyList(),
            ),
        )
        assertEquals(2, model.categories.size)
        assertEquals("Lebensmittel", model.categories.first().category)
        assertEquals(3_000L, model.categories.first().spentCents)
        assertEquals(75, model.categories.first().sharePercent)
        assertEquals(25, model.categories[1].sharePercent)
    }
}
