package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.BudgetStatus
import app.kiumu.accura.data.model.CancellationState
import app.kiumu.accura.data.model.DataAgeKind
import app.kiumu.accura.data.model.DebtKind
import app.kiumu.accura.data.model.HintItemStatus
import app.kiumu.accura.data.model.HintStatus
import app.kiumu.accura.data.model.HintType
import app.kiumu.accura.data.model.IncomePartKey
import app.kiumu.accura.data.model.MetricKind
import app.kiumu.accura.data.model.MetricStatus
import app.kiumu.accura.data.model.Necessity
import app.kiumu.accura.data.model.PayoffSource
import app.kiumu.accura.data.model.SalaryStatus
import app.kiumu.accura.data.model.ScheduleRowState
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KernTest {

    private fun standardInput(): FinanceInput {
        val base = Fixtures.fixedTestInput()
        val withAnchor = base.debts.first().copy(
            anchor = BankAnchorInput(
                day = LocalDate.of(2026, 7, 25),
                balanceCents = 852_500L,
                payoffQuoteCents = 860_000L,
                recordedDay = LocalDate.of(2026, 7, 26),
            ),
        )
        return base.copy(debts = listOf(withAnchor) + base.debts.drop(1))
    }

    @Test
    fun `Standard-Testdaten liefern exakte Vertragswerte fuer Uebersicht, Demnaechst, Budget und Schulden`() {
        val input = standardInput()
        val overview = ViewsKern.buildOverview(input)
        val upcoming = ViewsKern.buildUpcoming(input)
        val budget = ViewsKern.buildBudget(input)
        val debts = ViewsKern.buildDebts(input)

        assertFalse(overview.isEmpty)
        assertEquals(SalaryStatus.SET, overview.salaryStatus)
        assertEquals(135_075L, overview.accountsTotal.value)
        assertEquals(55_025L, overview.pocketsTotal.value)
        assertEquals(90_430L, overview.availableUntilSalary.value)
        assertEquals(5_319L, overview.dailyAllowance.value)
        assertEquals(14_355L, overview.freeMonthly.value)
        assertEquals(56L, overview.bufferMonths.value)
        assertEquals(LocalDate.of(2029, 12, 20), overview.debtFreeDay.day)
        assertEquals(listOf(7_166, 1_355, 1_000, 479), overview.incomeSplit?.parts?.map { it.shareBps })
        assertEquals(listOf(72, 13, 10, 5), overview.incomeSplit?.parts?.map { it.sharePercent })
        assertEquals(YearMonth.of(2026, 10), overview.nextRelief?.freeFromMonth)
        assertEquals(12_000L, overview.nextRelief?.monthlyReliefCents)

        assertEquals(LocalDate.of(2026, 8, 25), upcoming.nextSalaryDay)
        assertEquals(17, upcoming.daysUntilSalary)
        assertEquals(44_645L, upcoming.pendingPayments.value)
        assertEquals(listOf("Finanzierung A", "Versicherungen", "Ratenkredit"), upcoming.payments.map { it.name })

        assertEquals(BudgetStatus.WITHIN_BUDGET, budget.status)
        assertEquals(14_355L, budget.freeMonthly.value)

        assertEquals(3, debts.debts.size)
        assertEquals(894_500L, debts.remaining.value)
        // Nettovermoegen ist ausdruecklich als geschaetzt markiert (Audit 20.10.).
        assertEquals(MetricKind.ESTIMATED, overview.netWorth.kind)
    }

    @Test
    fun `Gehaltstag-Regel (Audit 20_10_ #4) - am Gehaltstag gilt der Zeitraum bis zum naechsten Gehalt`() {
        val today = LocalDate.of(2026, 8, 25)
        val input = FinanceInput(
            today = today,
            incomeCents = 300_000L,
            salaryDay = 25,
            accounts = listOf(
                AccountInput("a1", "Giro", app.kiumu.accura.data.model.AccountKind.BANK, 1, true, StandInput(today, 100_000L, today)),
            ),
            pockets = emptyList(),
            budgetItems = listOf(
                BudgetItemInput("b1", "Heute faellig", 10_000L, Necessity.ESSENTIAL, BudgetKind.EXPENSE, "Wohnen", 25, null, null, null, null, null, 1, true),
                BudgetItemInput("b2", "Miete am 1.", 40_000L, Necessity.ESSENTIAL, BudgetKind.EXPENSE, "Wohnen", 1, null, null, null, null, null, 2, true),
            ),
            debts = emptyList(),
        )
        val upcoming = ViewsKern.buildUpcoming(input)
        // Am 25.08. ist das naechste Gehalt am 25.09. (nicht heute!).
        assertEquals(LocalDate.of(2026, 9, 25), upcoming.nextSalaryDay)
        assertEquals(31, upcoming.daysUntilSalary)
        // Sowohl heute (25.08.) als auch am 01.09. faellige Zahlungen zaehlen mit; 25.09. zaehlt nicht.
        assertEquals(listOf("Heute faellig", "Miete am 1."), upcoming.payments.map { it.name })
        assertEquals(50_000L, upcoming.pendingPayments.value)
        assertEquals(50_000L, upcoming.availableUntilSalary.value)
        assertEquals(1_612L, upcoming.dailyAllowance.value) // floor(50000 / 31)
    }

    @Test
    fun `Gehaltstag und Zahlungen am Monatsende und im Schaltjahr`() {
        // Schaltjahr 2028, Tag 31 rutscht auf 29.02.
        val leapToday = LocalDate.of(2028, 2, 29)
        assertEquals(LocalDate.of(2028, 3, 31), CalendarKern.nextSalaryDay(leapToday, 31))
        val occ = CalendarKern.occurrencesInWindow(31, leapToday, LocalDate.of(2028, 3, 31))
        assertEquals(listOf(LocalDate.of(2028, 2, 29)), occ)

        // Kein Schaltjahr 2026, Tag 31 rutscht auf 28.02.
        val nonLeap = LocalDate.of(2026, 2, 28)
        assertEquals(LocalDate.of(2026, 3, 31), CalendarKern.nextSalaryDay(nonLeap, 31))
    }

    @Test
    fun `Abloesesumme-Obergrenze enthaelt seit letzter Rate aufgelaufene Zinsen (Audit 20_10_ #5)`() {
        val input = Fixtures.fixedTestInput()
        val debts = ViewsKern.buildDebts(input)
        val loan = debts.debts.first { it.id == "primary-loan" }
        val payoff = loan.payoff!!

        assertEquals(PayoffSource.ESTIMATED, payoff.source)
        // Letzte Rate am 20.07., heute 08.08. -> 19 von 31 Tagen des Monatszinses auf 851.870 ct (5 %) = 2.175 ct.
        assertEquals(2_175L, payoff.accruedInterestCents)
        assertEquals(8_519L, payoff.feeCapCents)
        assertEquals(851_870L + 2_175L + 8_519L, payoff.maxCents)

        // Zinsfreie Finanzierungen haben 0 aufgelaufene Zinsen.
        val instA = debts.debts.first { it.id == "installment-a" }
        assertEquals(0L, instA.payoff!!.accruedInterestCents)
    }

    @Test
    fun `Abbezahlte Kredite zaehlen nicht ins Datenalter (Audit 20_10_)`() {
        val today = LocalDate.of(2026, 8, 8)
        val oldPaidOffDebt = DebtInput(
            id = "old-paid",
            lender = "Alter Kredit",
            kind = DebtKind.LOAN,
            terms = LoanTermsInput(100_000L, 0, 50_000L, LocalDate.of(2025, 1, 1), 2, null, null),
            effectiveRateBps = 0,
            note = null,
            order = 1,
            active = true,
            anchor = BankAnchorInput(LocalDate.of(2025, 2, 1), 0L, null, LocalDate.of(2025, 2, 1)),
        )
        val input = FinanceInput(
            today = today,
            incomeCents = 200_000L,
            salaryDay = 25,
            accounts = listOf(
                AccountInput("a1", "Giro", app.kiumu.accura.data.model.AccountKind.BANK, 1, true, StandInput(today, 50_000L, today)),
            ),
            pockets = emptyList(),
            budgetItems = emptyList(),
            debts = listOf(oldPaidOffDebt),
        )
        val overview = ViewsKern.buildOverview(input)
        assertTrue(overview.dataAge.items.none { it.kind == DataAgeKind.DEBT })
        assertEquals(0, overview.dataAge.staleCount)
        assertEquals(today, overview.dataAge.oldestDay)
    }

    @Test
    fun `Einspar-Hinweise schliessen Sinnvoll aus und berechnen BGB-Kuendigungsfristen`() {
        // Kuendigungsfristen nach §§ 187, 188 BGB
        assertEquals(LocalDate.of(2026, 12, 1), NoticeKern.lastNoticeDayByDays(LocalDate.of(2026, 12, 31), 30))
        assertEquals(LocalDate.of(2026, 9, 30), NoticeKern.lastNoticeDayByMonths(LocalDate.of(2026, 12, 31), 3))
        assertEquals(LocalDate.of(2026, 2, 28), NoticeKern.lastNoticeDayByMonths(LocalDate.of(2026, 3, 31), 1))
        assertEquals(LocalDate.of(2028, 2, 29), NoticeKern.lastNoticeDayByMonths(LocalDate.of(2028, 3, 31), 1))
        assertEquals(LocalDate.of(2026, 2, 28), NoticeKern.lastNoticeDayByMonths(LocalDate.of(2026, 5, 30), 3))

        val today = LocalDate.of(2026, 8, 8)
        val worthwhileAbo = BudgetItemInput(
            "w1", "Sinnvolles Postfach", 1_000L, Necessity.WORTHWHILE, BudgetKind.EXPENSE, "Sonstiges",
            null, null, null, null, null, null, 1, true,
        )
        val streamA = BudgetItemInput(
            "s1", "Stream A", 1_299L, Necessity.OPTIONAL, BudgetKind.EXPENSE, " Abo ",
            null, "Streaming", "2026-12-31", null, 1, null, 2, true,
        )
        val streamB = BudgetItemInput(
            "s2", "Stream B", 999L, Necessity.UNNECESSARY, BudgetKind.EXPENSE, "Vertrag",
            null, "streaming", null, null, null, null, 3, true,
        )
        val input = FinanceInput(today, 300_000L, 25, emptyList(), emptyList(), listOf(worthwhileAbo, streamA, streamB), emptyList())
        val hints = ViewsKern.buildHints(input)

        assertEquals(2, hints.hints.size)
        val subHint = hints.hints.first { it.type == HintType.SUBSCRIPTIONS }
        val lowHint = hints.hints.first { it.type == HintType.LOW_NECESSITY }
        // „Sinnvoll“ (WORTHWHILE) darf NICHT zu niedriger Notwendigkeit zaehlen (Audit 20.10. #9).
        assertFalse(lowHint.items.any { it.id == "w1" })
        assertEquals(2_298L, subHint.monthlyCents)
        assertEquals(27_576L, subHint.yearlyCents)
        assertEquals(1, subHint.sameTypeGroups.size)
        assertEquals("streaming", subHint.sameTypeGroups.first().contractType)
        assertEquals(CancellationState.OPEN, subHint.items.first { it.id == "s1" }.cancellation?.state)
        assertEquals(LocalDate.of(2026, 11, 30), subHint.items.first { it.id == "s1" }.cancellation?.lastNoticeDay)

        // „Bewusst so“ blendet aus, Betragsaenderung holt Hinweis wieder zurueck.
        val waivedFp = HintsKern.hintFingerprint(streamA)
        val waivedStreamA = streamA.copy(waivedHintFingerprint = waivedFp)
        val waivedHints = ViewsKern.buildHints(input.copy(budgetItems = listOf(waivedStreamA, streamB)))
        val subAfterWaive = waivedHints.hints.first { it.type == HintType.SUBSCRIPTIONS }
        assertEquals(HintItemStatus.WAIVED, subAfterWaive.items.first { it.id == "s1" }.status)
        assertEquals(999L, subAfterWaive.monthlyCents)

        // Gleicher Betrag, geaenderter Name -> bleibt WAIVED.
        val renamed = waivedStreamA.copy(label = "Stream A Plus")
        assertEquals(HintItemStatus.WAIVED, HintsKern.itemStatus(renamed))

        // Betragsaenderung -> REOPENED.
        val changedAmount = waivedStreamA.copy(monthlyAmountCents = 1_499L)
        assertEquals(HintItemStatus.REOPENED, HintsKern.itemStatus(changedAmount))
        val reopenedHints = ViewsKern.buildHints(input.copy(budgetItems = listOf(changedAmount)))
        assertEquals(HintStatus.OPEN, reopenedHints.hints.first().status)
        assertEquals(1_499L, reopenedHints.hints.first().monthlyCents)
    }

    @Test
    fun `Tilgungsplan eines Kredits liefert bezahlte und offene Raten`() {
        val input = Fixtures.fixedTestInput()
        val schedule = ViewsKern.buildDebtSchedule(input, "primary-loan")
        assertNotNull(schedule)
        assertEquals(60, schedule!!.rows.size)
        assertTrue(schedule.rows.first().state == ScheduleRowState.PAID)
        assertTrue(schedule.rows.last().state == ScheduleRowState.UPCOMING)
        assertEquals(0L, schedule.residualCents)
        assertNull(ViewsKern.buildDebtSchedule(input, "unbekannt"))
    }

    @Test
    fun `Minus-Einkommensaufteilung und Export-Import-Roundtrip bleiben exakt`() {
        val input = Fixtures.fixedTestInput().copy(incomeCents = 150_000L)
        val overview = ViewsKern.buildOverview(input)
        val freePart = overview.incomeSplit!!.parts.first { it.key == IncomePartKey.FREE }
        assertEquals(-135_645L, freePart.cents)
        assertEquals(-90, freePart.sharePercent)

        val snapshot = ExportSnapshot(
            formatVersion = EXPORT_FORMAT_VERSION,
            settings = ExportSettings(300_000L, 25, "Europe/Berlin", 1_700_000_000_000L),
            accounts = listOf(ExportAccount("a1", "Giro", app.kiumu.accura.data.model.AccountKind.BANK, 1, true)),
            accountBalances = listOf(ExportAccountBalance("a1", LocalDate.of(2026, 8, 8), 120_000L, 1_700_000_000_000L)),
        )
        val encoded = ExportCodec.encode(snapshot)
        val decoded = ExportCodec.decode(encoded).getOrThrow()
        assertEquals(snapshot, decoded)
    }

    @Test
    fun `BGB 502 Entschädigung uebersteigt im letzten Laufzeitmonat nie die Restzinsen`() {
        val bound = Amortization.payoffUpperBound(
            balanceCents = 22_500L,
            remainingPaymentCount = 1,
            remainingInterestCents = 90L,
            accruedInterestCents = 45L,
        )
        assertTrue(bound.cappedByRemainingInterest)
        assertEquals(45L, bound.feeCapCents)
        assertEquals(90L, bound.accruedInterestCents + bound.feeCapCents)

        // Auch ueber buildDebts im letzten Laufzeitmonat bleibt extraCostVsPayoff >= 0.
        val lastMonthLoan = DebtInput(
            id = "last-month",
            lender = "Kurzläufer",
            kind = DebtKind.LOAN,
            terms = LoanTermsInput(
                principalCents = 100_000L,
                nominalRateBps = 800,
                monthlyPaymentCents = 50_600L,
                firstPaymentDay = LocalDate.of(2026, 7, 20),
                paymentCount = 2,
                finalPaymentCents = null,
                specialRepaymentYearlyCents = null,
            ),
            effectiveRateBps = 830,
            note = null,
            order = 1,
            active = true,
            anchor = null,
        )
        val debtsModel = ViewsKern.buildDebts(
            Fixtures.fixedTestInput().copy(
                today = LocalDate.of(2026, 8, 8),
                debts = listOf(lastMonthLoan),
            ),
        )
        val debt = debtsModel.debts.single()
        val payoff = debt.payoff!!
        assertTrue(payoff.accruedInterestCents + payoff.feeCapCents <= debtsModel.interestToEnd.value!!)
        assertTrue(payoff.maxCents <= debt.remainingTotalCents)
        assertTrue((debtsModel.extraCostVsPayoff.value ?: -1L) >= 0L)
    }

    @Test
    fun `ExportCodec lehnt kaputtes JSON und fachlich ungueltige Importe ab`() {
        val parseRes = ExportCodec.decode("{kaputt")
        assertTrue(parseRes.isFailure)
        assertTrue(parseRes.exceptionOrNull() is ExportCodec.ParseException)

        val badSalary = ExportSnapshot(
            formatVersion = EXPORT_FORMAT_VERSION,
            settings = ExportSettings(300_000L, 45, "Europe/Berlin", 1_700_000_000_000L),
        )
        val badSalaryRes = ExportCodec.decode(ExportCodec.encode(badSalary))
        assertTrue(badSalaryRes.isFailure)
        assertTrue(badSalaryRes.exceptionOrNull() is Validation.ValidationException)

        val duplicateIds = ExportSnapshot(
            formatVersion = EXPORT_FORMAT_VERSION,
            accounts = listOf(
                ExportAccount("dup", "Konto 1", app.kiumu.accura.data.model.AccountKind.BANK, 1, true),
                ExportAccount("dup", "Konto 2", app.kiumu.accura.data.model.AccountKind.BANK, 2, true),
            ),
        )
        assertTrue(ExportCodec.decode(ExportCodec.encode(duplicateIds)).isFailure)
    }
}
