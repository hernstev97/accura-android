package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.MetricKind
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionSource
import app.kiumu.accura.data.model.TransactionStatus
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpendingComparisonTest {

    private fun tx(
        id: String,
        amountCents: Long,
        day: LocalDate,
        category: String = SpendingKern.Categories.GROCERIES,
        direction: TransactionDirection = TransactionDirection.EXPENSE,
    ) = SpendingKern.TransactionInput(
        id = id,
        amountCents = amountCents,
        direction = direction,
        merchant = "Händler $id",
        category = category,
        day = day,
        timestampMillis = 1_786_183_200_000L,
        source = TransactionSource.CSV,
        status = TransactionStatus.CONFIRMED,
        dedupeHash = "hash-$id",
    )

    @Test
    fun `Wochen- und Tagesrahmen deckt Standardfall, Gehaltstag, 1 Tag, Restwoche, Minus und 0 Tage ab`() {
        // Standard: 904,30 € auf 17 Tage -> Tag = 53,19 €, Woche = floor(90430 * 7 / 17) = 372,35 €
        val std = requireNotNull(AllowanceKern.calculate(90_430L, 17))
        assertEquals(5_319L, std.dailyCents)
        assertEquals(37_235L, std.weeklyCents)
        assertFalse(std.isPartialWeek)
        assertFalse(std.isNegative)

        // Genau 1 Tag uebrig: Tages- und Wochenrahmen entsprechen dem vollen Restbetrag (kein Ueberrechnen)
        val oneDay = requireNotNull(AllowanceKern.calculate(4_500L, 1))
        assertEquals(4_500L, oneDay.dailyCents)
        assertEquals(4_500L, oneDay.weeklyCents)
        assertTrue(oneDay.isPartialWeek)

        // 3 Tage uebrig (< 7 Tage): Wochenrahmen begrenzt auf Restbetrag
        val threeDays = requireNotNull(AllowanceKern.calculate(9_000L, 3))
        assertEquals(3_000L, threeDays.dailyCents)
        assertEquals(9_000L, threeDays.weeklyCents)
        assertTrue(threeDays.isPartialWeek)

        // Genau 7 Tage uebrig: Wochenrahmen = voller Betrag, keine Teilwoche
        val sevenDays = requireNotNull(AllowanceKern.calculate(14_000L, 7))
        assertEquals(2_000L, sevenDays.dailyCents)
        assertEquals(14_000L, sevenDays.weeklyCents)
        assertFalse(sevenDays.isPartialWeek)

        // Negativer Betrag: kein freier Rahmen (0 Cent), Unterdeckung explizit ausgewiesen
        val negative = requireNotNull(AllowanceKern.calculate(-12_500L, 10))
        assertTrue(negative.isNegative)
        assertEquals(0L, negative.dailyCents)
        assertEquals(0L, negative.weeklyCents)
        assertEquals(12_500L, negative.deficitCents)

        // 0 oder negative Tage: null, niemals Division durch 0
        assertNull(AllowanceKern.calculate(10_000L, 0))
        assertNull(AllowanceKern.calculate(10_000L, -3))
    }

    @Test
    fun `ViewsKern buildOverview liefert berechneten Wochenrahmen inklusive Gehaltstag-Grenzfall`() {
        val overview = ViewsKern.buildOverview(Fixtures.fixedTestInput())
        assertEquals(17, overview.daysUntilSalary)
        assertEquals(MetricKind.CALCULATED, overview.weeklyAllowance?.kind)
        assertEquals(37_235L, overview.weeklyAllowance?.value)

        // Direkt am Gehaltstag (25.08.) gilt der Zeitraum bis 25.09. (31 Tage) -> keine Division durch 0
        val salaryDay = LocalDate.of(2026, 8, 25)
        val onSalaryDay = ViewsKern.buildOverview(
            FinanceInput(
                today = salaryDay,
                incomeCents = 300_000L,
                salaryDay = 25,
                accounts = listOf(AccountInput("a1", "Giro", AccountKind.BANK, 1, true, StandInput(salaryDay, 155_000L, salaryDay))),
                pockets = emptyList(),
                budgetItems = emptyList(),
                debts = emptyList(),
            ),
        )
        assertEquals(31, onSalaryDay.daysUntilSalary)
        assertEquals(5_000L, onSalaryDay.dailyAllowance.value)
        assertEquals(35_000L, onSalaryDay.weeklyAllowance?.value) // floor(155000 * 7 / 31) = 35000
        assertEquals(MetricKind.CALCULATED, onSalaryDay.weeklyAllowance?.kind)
    }

    @Test
    fun `Monatsvergleich berechnet Vormonat, 3-Monats-Schnitt und Kategorie-Deltas mit Lebensmittel-Fokus`() {
        val today = LocalDate.of(2026, 8, 20)
        val model = SpendingKern.buildSpending(
            SpendingKern.SpendingInput(
                today = today,
                selectedMonth = YearMonth.of(2026, 8),
                transactions = listOf(
                    // August (aktueller Monat): Lebensmittel 250 €, Transport 50 €, Einkommen 100 € -> Ausgaben 300 €
                    tx("a1", 25_000L, LocalDate.of(2026, 8, 5), SpendingKern.Categories.GROCERIES),
                    tx("a2", 5_000L, LocalDate.of(2026, 8, 6), SpendingKern.Categories.TRANSPORT),
                    tx("a3", 10_000L, LocalDate.of(2026, 8, 7), SpendingKern.Categories.INCOME, TransactionDirection.INCOME),
                    // Juli (Vormonat): Lebensmittel 200 €, Transport 50 €, Einkommen 80 € -> Ausgaben 250 €
                    tx("j1", 20_000L, LocalDate.of(2026, 7, 10), SpendingKern.Categories.GROCERIES),
                    tx("j2", 5_000L, LocalDate.of(2026, 7, 12), SpendingKern.Categories.TRANSPORT),
                    tx("j3", 8_000L, LocalDate.of(2026, 7, 15), SpendingKern.Categories.INCOME, TransactionDirection.INCOME),
                    // Juni (-2): Lebensmittel 180 €, Transport 50 € -> Ausgaben 230 €
                    tx("u1", 18_000L, LocalDate.of(2026, 6, 10), SpendingKern.Categories.GROCERIES),
                    tx("u2", 5_000L, LocalDate.of(2026, 6, 12), SpendingKern.Categories.TRANSPORT),
                    // Mai (-3): Lebensmittel 220 €, Transport 50 € -> Ausgaben 270 €
                    tx("m1", 22_000L, LocalDate.of(2026, 5, 10), SpendingKern.Categories.GROCERIES),
                    tx("m2", 5_000L, LocalDate.of(2026, 5, 12), SpendingKern.Categories.TRANSPORT),
                ),
                budgetItems = emptyList(),
            ),
        )

        val comp = requireNotNull(model.monthlyComparison)
        assertEquals(YearMonth.of(2026, 7), comp.previousMonth)
        assertTrue(comp.hasPreviousMonthData)
        assertEquals(25_000L, comp.previousExpensesCents)
        assertEquals(5_000L, comp.expensesDeltaVsPreviousCents)
        assertEquals(20, comp.expensesDeltaVsPreviousPercent) // +50 / 250 = +20 %

        assertEquals(8_000L, comp.previousIncomeCents)
        assertEquals(2_000L, comp.incomeDeltaVsPreviousCents)
        assertEquals(25, comp.incomeDeltaVsPreviousPercent) // +20 / 80 = +25 %

        // 3-Monats-Schnitt Ausgaben: (250 + 230 + 270) / 3 = 250 €
        assertEquals(3, comp.threeMonthSampleCount)
        assertEquals(25_000L, comp.threeMonthAvgExpensesCents)
        assertEquals(5_000L, comp.expensesDeltaVsThreeMonthAvgCents)
        assertEquals(20, comp.expensesDeltaVsThreeMonthAvgPercent)

        // Lebensmittel steht zuerst und zeigt +25 % gegen Vormonat und +25 % gegen 3-Monats-Schnitt (200 €)
        val groceries = comp.categories.first()
        assertTrue(groceries.isGroceries)
        assertEquals(SpendingKern.Categories.GROCERIES, groceries.category)
        assertEquals(25_000L, groceries.currentCents)
        assertEquals(20_000L, groceries.previousMonthCents)
        assertEquals(5_000L, groceries.deltaVsPreviousCents)
        assertEquals(25, groceries.deltaVsPreviousPercent)
        assertEquals(20_000L, groceries.threeMonthAvgCents)
        assertEquals(25, groceries.deltaVsThreeMonthAvgPercent)

        // Transport unveraendert: 0 Cent, 0 %
        val transport = comp.categories.first { it.category == SpendingKern.Categories.TRANSPORT }
        assertEquals(0L, transport.deltaVsPreviousCents)
        assertEquals(0, transport.deltaVsPreviousPercent)
    }

    @Test
    fun `Monatsvergleich ohne Vorgaengerdaten ist null und bei Basis 0 ohne Prozent-Division`() {
        val today = LocalDate.of(2026, 8, 8)
        val singleMonth = SpendingKern.buildSpending(
            SpendingKern.SpendingInput(
                today = today,
                selectedMonth = YearMonth.of(2026, 8),
                transactions = listOf(tx("1", 10_000L, today)),
                budgetItems = emptyList(),
            ),
        )
        assertNull(singleMonth.monthlyComparison)

        // Vormonat hatte nur Einkommen (0 € Ausgaben) -> Prozent-Delta fuer Ausgaben bleibt null (keine Div/0)
        val prevIncomeOnly = SpendingKern.buildSpending(
            SpendingKern.SpendingInput(
                today = today,
                selectedMonth = YearMonth.of(2026, 8),
                transactions = listOf(
                    tx("1", 10_000L, today, SpendingKern.Categories.GROCERIES),
                    tx("2", 50_000L, LocalDate.of(2026, 7, 15), SpendingKern.Categories.INCOME, TransactionDirection.INCOME),
                ),
                budgetItems = emptyList(),
            ),
        )
        val comp = requireNotNull(prevIncomeOnly.monthlyComparison)
        assertEquals(0L, comp.previousExpensesCents)
        assertEquals(10_000L, comp.expensesDeltaVsPreviousCents)
        assertNull(comp.expensesDeltaVsPreviousPercent)
    }
}
