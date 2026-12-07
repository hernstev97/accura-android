package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.DebtKind
import app.kiumu.accura.data.model.Necessity
import java.time.LocalDate
import java.time.YearMonth

/**
 * Vollständig ausgedachte, anonyme Beispieldaten (keine echten Finanzdaten).
 * Dienen sowohl Tests (mit festem Datum 2026-08-08) als auch dem Menüpunkt
 * „Beispieldaten laden“ im lokalen Modus.
 */
object Fixtures {

    val FIXED_TODAY: LocalDate = LocalDate.of(2026, 8, 8)

    fun fixedTestInput(): FinanceInput = FinanceInput(
        today = FIXED_TODAY,
        incomeCents = 300_000L,
        salaryDay = 25,
        accounts = listOf(
            AccountInput("daily-account", "Alltagskonto", AccountKind.BANK, 1, true, StandInput(FIXED_TODAY, 120_025L, FIXED_TODAY)),
            AccountInput("travel-wallet", "Reise-Wallet", AccountKind.WALLET, 2, true, StandInput(FIXED_TODAY, 12_050L, FIXED_TODAY)),
            AccountInput("cash-box", "Bargeld", AccountKind.CASH, 3, true, StandInput(FIXED_TODAY, 3_000L, FIXED_TODAY)),
            AccountInput("old-account", "Altes Konto", AccountKind.BANK, 4, false, StandInput(LocalDate.of(2026, 1, 2), 99_999L, LocalDate.of(2026, 1, 2))),
        ),
        pockets = listOf(
            PocketInput("home-reserve", "daily-account", "Wohnen", 1, true, StandInput(FIXED_TODAY, 30_000L, FIXED_TODAY)),
            PocketInput("food-reserve", "daily-account", "Lebensmittel", 2, true, StandInput(FIXED_TODAY, 15_025L, FIXED_TODAY)),
            PocketInput("trip-reserve", "travel-wallet", "Reise", 3, true, StandInput(FIXED_TODAY, 7_500L, FIXED_TODAY)),
            PocketInput("tech-reserve", "daily-account", "Technik", 4, true, StandInput(FIXED_TODAY, 0L, FIXED_TODAY)),
            PocketInput("gift-reserve", "daily-account", "Geschenke", 5, true, StandInput(FIXED_TODAY, 2_500L, FIXED_TODAY)),
        ),
        budgetItems = listOf(
            BudgetItemInput("housing", "Wohnen", 100_000L, Necessity.ESSENTIAL, BudgetKind.EXPENSE, "Wohnen", 1, null, null, null, null, null, 1, true),
            BudgetItemInput("groceries", "Lebensmittel", 50_000L, Necessity.ESSENTIAL, BudgetKind.EXPENSE, "Lebensmittel", 5, null, null, null, null, null, 2, true),
            BudgetItemInput("reserve", "Rücklagen", 30_000L, Necessity.WORTHWHILE, BudgetKind.RESERVE, "Rücklage", null, null, null, null, null, null, 3, true),
            BudgetItemInput("utilities", "Nebenkosten", 20_000L, Necessity.NECESSARY, BudgetKind.EXPENSE, "Wohnen", null, null, null, null, null, null, 4, true),
            BudgetItemInput("mobility", "Mobilität", 15_000L, Necessity.NECESSARY, BudgetKind.EXPENSE, "Mobilität", null, null, null, null, null, null, 5, true),
            BudgetItemInput("insurance", "Versicherungen", 10_000L, Necessity.ESSENTIAL, BudgetKind.EXPENSE, "Versicherung", 15, null, null, null, null, null, 6, true),
            BudgetItemInput("fitness", "Fitness", 6_000L, Necessity.OPTIONAL, BudgetKind.EXPENSE, "Abo", null, null, "2026-12-31", null, 1, null, 7, true),
            BudgetItemInput("internet", "Internet", 5_000L, Necessity.NECESSARY, BudgetKind.EXPENSE, "Wohnen", null, null, null, null, null, null, 8, true),
            BudgetItemInput("gifts", "Geschenke", 5_000L, Necessity.UNNECESSARY, BudgetKind.EXPENSE, "Freizeit", null, null, null, null, null, null, 9, true),
            BudgetItemInput("subscriptions", "Abos", 4_000L, Necessity.OPTIONAL, BudgetKind.EXPENSE, "Abo", null, null, null, null, null, null, 10, true),
        ),
        debts = listOf(
            DebtInput(
                id = "primary-loan",
                lender = "Ratenkredit",
                kind = DebtKind.LOAN,
                terms = LoanTermsInput(1_200_000L, 500, 22_645L, LocalDate.of(2025, 1, 20), 60, null, null),
                effectiveRateBps = 512,
                note = null,
                order = 1,
                active = true,
                anchor = null,
            ),
            DebtInput(
                id = "installment-a",
                lender = "Finanzierung A",
                kind = DebtKind.INSTALLMENT,
                terms = LoanTermsInput(36_000L, 0, 12_000L, LocalDate.of(2026, 7, 15), 3, null, null),
                effectiveRateBps = 0,
                note = null,
                order = 2,
                active = true,
                anchor = null,
            ),
            DebtInput(
                id = "installment-b",
                lender = "Finanzierung B",
                kind = DebtKind.INSTALLMENT,
                terms = LoanTermsInput(36_000L, 0, 6_000L, LocalDate.of(2026, 5, 31), 6, null, null),
                effectiveRateBps = 0,
                note = null,
                order = 3,
                active = true,
                anchor = null,
            ),
        ),
    )

    /** Realistische anonyme Beispieldaten relativ zum aktuellen Datum [today]. */
    fun liveSampleInput(today: LocalDate): FinanceInput {
        val thisMonth = YearMonth.from(today)
        val prevMonth = thisMonth.minusMonths(1)
        val twoMonthsAgo = thisMonth.minusMonths(2)
        val anchorDay = today.minusDays(14)
        val contractEnd = thisMonth.plusMonths(4).atEndOfMonth().toString()
        val secondContractEnd = thisMonth.plusMonths(2).atEndOfMonth().toString()
        val loanFirstDay = thisMonth.minusMonths(18).atDay(20)
        val instAFirstDay = prevMonth.atDay(15)
        val instBFirstDay = CalendarKern.dayInMonth(twoMonthsAgo, 31)

        return FinanceInput(
            today = today,
            incomeCents = 300_000L,
            salaryDay = 25,
            accounts = listOf(
                AccountInput("daily-account", "Alltagskonto", AccountKind.BANK, 1, true, StandInput(today, 120_025L, today)),
                AccountInput("travel-wallet", "Reise-Wallet", AccountKind.WALLET, 2, true, StandInput(today, 12_050L, today)),
                AccountInput("cash-box", "Bargeld", AccountKind.CASH, 3, true, StandInput(today.minusDays(2), 3_000L, today.minusDays(2))),
                AccountInput("old-account", "Altes Konto", AccountKind.BANK, 4, false, StandInput(today.minusMonths(6), 99_999L, today.minusMonths(6))),
            ),
            pockets = listOf(
                PocketInput("home-reserve", "daily-account", "Wohnen", 1, true, StandInput(today, 30_000L, today)),
                PocketInput("food-reserve", "daily-account", "Lebensmittel", 2, true, StandInput(today, 15_025L, today)),
                PocketInput("trip-reserve", "travel-wallet", "Reise", 3, true, StandInput(today, 7_500L, today)),
                PocketInput("tech-reserve", "daily-account", "Technik", 4, true, StandInput(today, 0L, today)),
                PocketInput("gift-reserve", "daily-account", "Geschenke", 5, true, StandInput(today, 2_500L, today)),
            ),
            budgetItems = listOf(
                BudgetItemInput("housing", "Wohnen", 100_000L, Necessity.ESSENTIAL, BudgetKind.EXPENSE, "Wohnen", 1, null, null, null, null, null, 1, true),
                BudgetItemInput("groceries", "Lebensmittel", 50_000L, Necessity.ESSENTIAL, BudgetKind.EXPENSE, "Lebensmittel", 5, null, null, null, null, null, 2, true),
                BudgetItemInput("reserve", "Rücklagen", 30_000L, Necessity.WORTHWHILE, BudgetKind.RESERVE, "Rücklage", null, null, null, null, null, null, 3, true),
                BudgetItemInput("utilities", "Nebenkosten", 20_000L, Necessity.NECESSARY, BudgetKind.EXPENSE, "Wohnen", null, null, null, null, null, null, 4, true),
                BudgetItemInput("mobility", "Mobilität", 15_000L, Necessity.NECESSARY, BudgetKind.EXPENSE, "Mobilität", null, null, null, null, null, null, 5, true),
                BudgetItemInput("insurance", "Versicherungen", 10_000L, Necessity.ESSENTIAL, BudgetKind.EXPENSE, "Versicherung", 15, null, null, null, null, null, 6, true),
                BudgetItemInput("fitness", "Fitnessstudio", 4_500L, Necessity.OPTIONAL, BudgetKind.EXPENSE, "Abo", null, null, contractEnd, null, 1, null, 7, true),
                BudgetItemInput("internet", "Internet & Mobilfunk", 5_000L, Necessity.NECESSARY, BudgetKind.EXPENSE, "Vertrag", 18, null, secondContractEnd, 28, null, null, 8, true),
                BudgetItemInput("gifts", "Geschenke", 5_000L, Necessity.UNNECESSARY, BudgetKind.EXPENSE, "Freizeit", null, null, null, null, null, null, 9, true),
                BudgetItemInput("stream-video", "Streaming A", 1_299L, Necessity.OPTIONAL, BudgetKind.EXPENSE, "Abo", 12, "Streaming", null, null, null, null, 10, true),
                BudgetItemInput("stream-music", "Streaming B", 1_099L, Necessity.OPTIONAL, BudgetKind.EXPENSE, "Abo", 20, "Streaming", null, null, null, null, 11, true),
            ),
            debts = listOf(
                DebtInput(
                    id = "primary-loan",
                    lender = "Ratenkredit",
                    kind = DebtKind.LOAN,
                    terms = LoanTermsInput(1_200_000L, 500, 22_645L, loanFirstDay, 60, null, 120_000L),
                    effectiveRateBps = 512,
                    note = "Sondertilgung bis 1.200 € jährlich möglich",
                    order = 1,
                    active = true,
                    anchor = BankAnchorInput(anchorDay, 852_500L, null, anchorDay),
                ),
                DebtInput(
                    id = "installment-a",
                    lender = "Finanzierung A",
                    kind = DebtKind.INSTALLMENT,
                    terms = LoanTermsInput(36_000L, 0, 12_000L, instAFirstDay, 3, null, null),
                    effectiveRateBps = 0,
                    note = null,
                    order = 2,
                    active = true,
                    anchor = null,
                ),
                DebtInput(
                    id = "installment-b",
                    lender = "Finanzierung B",
                    kind = DebtKind.INSTALLMENT,
                    terms = LoanTermsInput(36_000L, 0, 6_000L, instBFirstDay, 6, null, null),
                    effectiveRateBps = 0,
                    note = null,
                    order = 3,
                    active = true,
                    anchor = null,
                ),
            ),
        )
    }
}
