package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.DebtKind
import app.kiumu.accura.data.model.Necessity
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionSource
import app.kiumu.accura.data.model.TransactionStatus
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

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

    fun liveSampleTransactions(today: LocalDate): List<SpendingKern.TransactionInput> {
        val zone = ZoneId.of("Europe/Berlin")
        val month = YearMonth.from(today)
        fun ts(day: LocalDate, hour: Int): Long = day.atTime(hour, 15).atZone(zone).toInstant().toEpochMilli()
        fun dayClamped(dom: Int): LocalDate = CalendarKern.dayInMonth(month, dom.coerceAtMost(today.dayOfMonth))

        val d1 = dayClamped(2)
        val d2 = dayClamped(4)
        val d3 = dayClamped(5)
        val d4 = dayClamped(6)
        val d5 = dayClamped(7)
        val d6 = today.minusDays(1).let { if (YearMonth.from(it) == month) it else today }
        val prevMonthDay = month.minusMonths(1).atDay(18)
        val prevMonthDay2 = month.minusMonths(1).atDay(8)
        val prev2MonthDay = month.minusMonths(2).atDay(14)
        val prev2MonthDay2 = month.minusMonths(2).atDay(6)
        val prev3MonthDay = month.minusMonths(3).atDay(12)

        return listOf(
            SpendingKern.TransactionInput(
                id = "tx-draft-1",
                amountCents = 1_450L,
                direction = TransactionDirection.EXPENSE,
                merchant = "REWE Markt",
                category = SpendingKern.Categories.GROCERIES,
                day = today,
                timestampMillis = ts(today, 11),
                source = TransactionSource.REVOLUT_PUSH,
                status = TransactionStatus.DRAFT,
                dedupeHash = "sample-draft-1",
                accountId = "daily-account",
                note = null,
            ),
            SpendingKern.TransactionInput(
                id = "tx-draft-2",
                amountCents = 2_200L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Kino am Park",
                category = SpendingKern.Categories.OTHER,
                day = today,
                timestampMillis = ts(today, 9),
                source = TransactionSource.REVOLUT_PUSH,
                status = TransactionStatus.DRAFT,
                dedupeHash = "sample-draft-2",
                accountId = "daily-account",
                note = null,
            ),
            SpendingKern.TransactionInput(
                id = "tx-conf-1",
                amountCents = 11_280L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Edeka",
                category = SpendingKern.Categories.GROCERIES,
                day = d4,
                timestampMillis = ts(d4, 17),
                source = TransactionSource.REVOLUT_PUSH,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-conf-1",
                accountId = "daily-account",
                note = "Wocheneinkauf",
            ),
            SpendingKern.TransactionInput(
                id = "tx-conf-2",
                amountCents = 6_420L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Lidl",
                category = SpendingKern.Categories.GROCERIES,
                day = d2,
                timestampMillis = ts(d2, 16),
                source = TransactionSource.REVOLUT_PUSH,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-conf-2",
                accountId = "daily-account",
                note = null,
            ),
            SpendingKern.TransactionInput(
                id = "tx-conf-3",
                amountCents = 840L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Bäckerei Sonnenschein",
                category = SpendingKern.Categories.GROCERIES,
                day = d6,
                timestampMillis = ts(d6, 8),
                source = TransactionSource.MANUAL,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-conf-3",
                accountId = "cash-box",
                note = null,
            ),
            SpendingKern.TransactionInput(
                id = "tx-conf-4",
                amountCents = 4_900L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Stadtwerke ÖPNV",
                category = SpendingKern.Categories.TRANSPORT,
                day = d1,
                timestampMillis = ts(d1, 10),
                source = TransactionSource.REVOLUT_PUSH,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-conf-4",
                accountId = "daily-account",
                note = "Monatskarte",
            ),
            SpendingKern.TransactionInput(
                id = "tx-conf-5",
                amountCents = 1_250L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Café Ecke",
                category = SpendingKern.Categories.DINING_OUT,
                day = d5,
                timestampMillis = ts(d5, 14),
                source = TransactionSource.MANUAL,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-conf-5",
                accountId = "cash-box",
                note = null,
            ),
            SpendingKern.TransactionInput(
                id = "tx-conf-6",
                amountCents = 1_890L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Apotheke",
                category = SpendingKern.Categories.HEALTH,
                day = d3,
                timestampMillis = ts(d3, 12),
                source = TransactionSource.REVOLUT_PUSH,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-conf-6",
                accountId = "daily-account",
                note = null,
            ),
            SpendingKern.TransactionInput(
                id = "tx-conf-7",
                amountCents = 3_500L,
                direction = TransactionDirection.INCOME,
                merchant = "Person A (Auslage)",
                category = SpendingKern.Categories.INCOME,
                day = d5,
                timestampMillis = ts(d5, 19),
                source = TransactionSource.REVOLUT_PUSH,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-conf-7",
                accountId = "daily-account",
                note = "Geteilte Rechnung",
            ),
            SpendingKern.TransactionInput(
                id = "tx-prev-1",
                amountCents = 16_250L,
                direction = TransactionDirection.EXPENSE,
                merchant = "REWE Markt",
                category = SpendingKern.Categories.GROCERIES,
                day = prevMonthDay,
                timestampMillis = ts(prevMonthDay, 18),
                source = TransactionSource.REVOLUT_PUSH,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-prev-1",
                accountId = "daily-account",
                note = null,
            ),
            SpendingKern.TransactionInput(
                id = "tx-prev-2",
                amountCents = 4_900L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Stadtwerke ÖPNV",
                category = SpendingKern.Categories.TRANSPORT,
                day = prevMonthDay2,
                timestampMillis = ts(prevMonthDay2, 9),
                source = TransactionSource.CSV,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-prev-2",
                accountId = "daily-account",
                note = null,
            ),
            SpendingKern.TransactionInput(
                id = "tx-prev-3",
                amountCents = 2_400L,
                direction = TransactionDirection.INCOME,
                merchant = "Person A (Auslage)",
                category = SpendingKern.Categories.INCOME,
                day = prevMonthDay2,
                timestampMillis = ts(prevMonthDay2, 19),
                source = TransactionSource.REVOLUT_PUSH,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-prev-3",
                accountId = "daily-account",
                note = null,
            ),
            SpendingKern.TransactionInput(
                id = "tx-prev2-1",
                amountCents = 17_800L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Edeka",
                category = SpendingKern.Categories.GROCERIES,
                day = prev2MonthDay,
                timestampMillis = ts(prev2MonthDay, 17),
                source = TransactionSource.CSV,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-prev2-1",
                accountId = "daily-account",
                note = null,
            ),
            SpendingKern.TransactionInput(
                id = "tx-prev2-2",
                amountCents = 4_900L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Stadtwerke ÖPNV",
                category = SpendingKern.Categories.TRANSPORT,
                day = prev2MonthDay2,
                timestampMillis = ts(prev2MonthDay2, 10),
                source = TransactionSource.CSV,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-prev2-2",
                accountId = "daily-account",
                note = null,
            ),
            SpendingKern.TransactionInput(
                id = "tx-prev3-1",
                amountCents = 15_400L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Lidl",
                category = SpendingKern.Categories.GROCERIES,
                day = prev3MonthDay,
                timestampMillis = ts(prev3MonthDay, 16),
                source = TransactionSource.CSV,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "sample-prev3-1",
                accountId = "daily-account",
                note = null,
            ),
        )
    }

    fun liveSampleMerchantRules(today: LocalDate): List<SpendingKern.MerchantRuleInput> {
        val ts = today.atStartOfDay(ZoneId.of("Europe/Berlin")).toInstant().toEpochMilli()
        return listOf(
            SpendingKern.MerchantRuleInput(
                merchantPattern = "rewe markt",
                category = SpendingKern.Categories.GROCERIES,
                direction = TransactionDirection.EXPENSE,
                updatedAtEpochMs = ts,
            ),
            SpendingKern.MerchantRuleInput(
                merchantPattern = "edeka",
                category = SpendingKern.Categories.GROCERIES,
                direction = TransactionDirection.EXPENSE,
                updatedAtEpochMs = ts,
            ),
        )
    }
}
