@file:UseSerializers(CalendarDaySerializer::class)

package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.CalendarDay
import app.kiumu.accura.data.model.CalendarDaySerializer
import app.kiumu.accura.data.model.DebtKind
import app.kiumu.accura.data.model.Necessity
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionSource
import app.kiumu.accura.data.model.TransactionStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.Json

const val EXPORT_FORMAT_VERSION = 2

@Serializable
data class ExportSettings(
    val monthlyIncomeCents: Long? = null,
    val salaryDay: Int? = null,
    val homeTimeZone: String = "Europe/Berlin",
    val createdAt: Long,
)

@Serializable
data class ExportAccount(
    val id: String,
    val name: String,
    val kind: AccountKind,
    val order: Int,
    val active: Boolean,
)

@Serializable
data class ExportAccountBalance(
    val accountId: String,
    val day: CalendarDay,
    val balanceCents: Long,
    val recordedAt: Long,
)

@Serializable
data class ExportPocket(
    val id: String,
    val accountId: String,
    val name: String,
    val order: Int,
    val active: Boolean,
)

@Serializable
data class ExportPocketBalance(
    val pocketId: String,
    val day: CalendarDay,
    val balanceCents: Long,
    val recordedAt: Long,
)

@Serializable
data class ExportBudgetItem(
    val id: String,
    val label: String,
    val monthlyAmountCents: Long,
    val necessity: Necessity,
    val kind: BudgetKind,
    val category: String,
    val dueDay: Int? = null,
    val contractType: String? = null,
    val contractEndDay: String? = null,
    val noticePeriodDays: Int? = null,
    val noticePeriodMonths: Int? = null,
    val note: String? = null,
    val waivedHintAt: Long? = null,
    val waivedHintFingerprint: String? = null,
    val order: Int,
    val active: Boolean,
)

@Serializable
data class ExportDebt(
    val id: String,
    val lender: String,
    val kind: DebtKind,
    val principalCents: Long,
    val nominalRateBps: Int,
    val effectiveRateBps: Int,
    val monthlyPaymentCents: Long,
    val firstPaymentDay: CalendarDay,
    val paymentCount: Int,
    val finalPaymentCents: Long? = null,
    val specialRepaymentYearlyCents: Long? = null,
    val note: String? = null,
    val order: Int,
    val active: Boolean,
)

@Serializable
data class ExportDebtBalance(
    val debtId: String,
    val day: CalendarDay,
    val balanceCents: Long,
    val payoffQuoteCents: Long? = null,
    val recordedAt: Long,
)

@Serializable
data class ExportHouseholdMember(
    val id: String,
    val label: String,
    val dailyKcal: Int,
    val active: Boolean,
)

@Serializable
data class ExportTransaction(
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
data class ExportMerchantRule(
    val merchantPattern: String,
    val category: String,
    val direction: TransactionDirection,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class ExportSnapshot(
    val formatVersion: Int = EXPORT_FORMAT_VERSION,
    val settings: ExportSettings? = null,
    val accounts: List<ExportAccount> = emptyList(),
    val accountBalances: List<ExportAccountBalance> = emptyList(),
    val pockets: List<ExportPocket> = emptyList(),
    val pocketBalances: List<ExportPocketBalance> = emptyList(),
    val budgetItems: List<ExportBudgetItem> = emptyList(),
    val debts: List<ExportDebt> = emptyList(),
    val debtBalances: List<ExportDebtBalance> = emptyList(),
    val householdMembers: List<ExportHouseholdMember> = emptyList(),
    val transactions: List<ExportTransaction> = emptyList(),
    val merchantRules: List<ExportMerchantRule> = emptyList(),
)

object ExportCodec {
    class ParseException : IllegalArgumentException()

    val json: Json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = false
    }

    fun encode(snapshot: ExportSnapshot): String = json.encodeToString(ExportSnapshot.serializer(), snapshot)

    fun decode(raw: String): Result<ExportSnapshot> = runCatching {
        val snapshot = try {
            json.decodeFromString(ExportSnapshot.serializer(), raw)
        } catch (_: Throwable) {
            throw ParseException()
        }
        if (snapshot.formatVersion !in 1..EXPORT_FORMAT_VERSION) {
            throw Validation.ValidationException("formatVersion", "Nicht unterstützte Sicherungsversion (${snapshot.formatVersion}).")
        }
        validateSnapshot(snapshot)
    }

    private fun validateSnapshot(snapshot: ExportSnapshot): ExportSnapshot {
        val cleanSettings = snapshot.settings?.let { s ->
            s.monthlyIncomeCents?.let { Validation.nonNegativeCents(it, "settings.monthlyIncomeCents").getOrThrow() }
            Validation.dayOfMonth(s.salaryDay, "settings.salaryDay").getOrThrow()
            val zone = Validation.timeZone(s.homeTimeZone).getOrThrow()
            s.copy(homeTimeZone = zone)
        }

        val cleanAccounts = snapshot.accounts.mapIndexed { idx, acc ->
            val id = Validation.requiredText(acc.id, "accounts.$idx.id", 128).getOrThrow()
            val name = Validation.requiredText(acc.name, "accounts.$idx.name", Validation.MAX_NAME_LENGTH).getOrThrow()
            val order = Validation.orderValue(acc.order, "accounts.$idx.order").getOrThrow()
            acc.copy(id = id, name = name, order = order)
        }
        val accountIds = cleanAccounts.map { it.id }.toSet()
        if (accountIds.size != cleanAccounts.size) {
            throw Validation.ValidationException("accounts", "Doppelte Konto-IDs in der Sicherungsdatei.")
        }

        val seenAccountDays = HashSet<Pair<String, CalendarDay>>()
        val cleanAccountBalances = snapshot.accountBalances.mapIndexed { idx, entry ->
            val accountId = Validation.requiredText(entry.accountId, "accountBalances.$idx.accountId", 128).getOrThrow()
            if (accountId !in accountIds) {
                throw Validation.ValidationException("accountBalances.$idx.accountId", "Kontostand verweist auf unbekanntes Konto.")
            }
            if (!seenAccountDays.add(accountId to entry.day)) {
                throw Validation.ValidationException("accountBalances.$idx.day", "Doppelter Kontostand für denselben Tag.")
            }
            val balance = Validation.signedCents(entry.balanceCents, "accountBalances.$idx.balanceCents").getOrThrow()
            entry.copy(accountId = accountId, balanceCents = balance)
        }

        val cleanPockets = snapshot.pockets.mapIndexed { idx, pocket ->
            val id = Validation.requiredText(pocket.id, "pockets.$idx.id", 128).getOrThrow()
            val accountId = Validation.requiredText(pocket.accountId, "pockets.$idx.accountId", 128).getOrThrow()
            if (accountId !in accountIds) {
                throw Validation.ValidationException("pockets.$idx.accountId", "Pocket verweist auf unbekanntes Konto.")
            }
            val name = Validation.requiredText(pocket.name, "pockets.$idx.name", Validation.MAX_NAME_LENGTH).getOrThrow()
            val order = Validation.orderValue(pocket.order, "pockets.$idx.order").getOrThrow()
            pocket.copy(id = id, accountId = accountId, name = name, order = order)
        }
        val pocketIds = cleanPockets.map { it.id }.toSet()
        if (pocketIds.size != cleanPockets.size) {
            throw Validation.ValidationException("pockets", "Doppelte Pocket-IDs in der Sicherungsdatei.")
        }

        val seenPocketDays = HashSet<Pair<String, CalendarDay>>()
        val cleanPocketBalances = snapshot.pocketBalances.mapIndexed { idx, entry ->
            val pocketId = Validation.requiredText(entry.pocketId, "pocketBalances.$idx.pocketId", 128).getOrThrow()
            if (pocketId !in pocketIds) {
                throw Validation.ValidationException("pocketBalances.$idx.pocketId", "Pocket-Stand verweist auf unbekanntes Pocket.")
            }
            if (!seenPocketDays.add(pocketId to entry.day)) {
                throw Validation.ValidationException("pocketBalances.$idx.day", "Doppelter Pocket-Stand für denselben Tag.")
            }
            val balance = Validation.signedCents(entry.balanceCents, "pocketBalances.$idx.balanceCents").getOrThrow()
            entry.copy(pocketId = pocketId, balanceCents = balance)
        }

        val cleanBudgetItems = snapshot.budgetItems.mapIndexed { idx, item ->
            val id = Validation.requiredText(item.id, "budgetItems.$idx.id", 128).getOrThrow()
            val label = Validation.requiredText(item.label, "budgetItems.$idx.label", Validation.MAX_NAME_LENGTH).getOrThrow()
            val amount = Validation.nonNegativeCents(item.monthlyAmountCents, "budgetItems.$idx.monthlyAmountCents").getOrThrow()
            val category = Validation.requiredText(item.category, "budgetItems.$idx.category", Validation.MAX_CATEGORY_LENGTH).getOrThrow()
            Validation.dayOfMonth(item.dueDay, "budgetItems.$idx.dueDay").getOrThrow()
            val contractType = Validation.optionalText(item.contractType, "budgetItems.$idx.contractType", Validation.MAX_NAME_LENGTH).getOrThrow()
            val (contractEnd, noticeDays, noticeMonths) = Validation.validateNotice(
                item.contractEndDay,
                item.noticePeriodDays,
                item.noticePeriodMonths,
            ).getOrThrow()
            val note = Validation.optionalText(item.note, "budgetItems.$idx.note", Validation.MAX_NOTE_LENGTH, allowNewlines = true).getOrThrow()
            val order = Validation.orderValue(item.order, "budgetItems.$idx.order").getOrThrow()
            item.copy(
                id = id,
                label = label,
                monthlyAmountCents = amount,
                category = category,
                contractType = contractType,
                contractEndDay = contractEnd,
                noticePeriodDays = noticeDays,
                noticePeriodMonths = noticeMonths,
                note = note,
                order = order,
            )
        }
        if (cleanBudgetItems.map { it.id }.toSet().size != cleanBudgetItems.size) {
            throw Validation.ValidationException("budgetItems", "Doppelte Budgetposten-IDs in der Sicherungsdatei.")
        }

        val cleanDebts = snapshot.debts.mapIndexed { idx, debt ->
            val id = Validation.requiredText(debt.id, "debts.$idx.id", 128).getOrThrow()
            val lender = Validation.requiredText(debt.lender, "debts.$idx.lender", Validation.MAX_NAME_LENGTH).getOrThrow()
            val principal = Validation.nonNegativeCents(debt.principalCents, "debts.$idx.principalCents").getOrThrow()
            val payment = Validation.nonNegativeCents(debt.monthlyPaymentCents, "debts.$idx.monthlyPaymentCents").getOrThrow()
            if (debt.effectiveRateBps !in 0..10_000) {
                throw Validation.ValidationException("debts.$idx.effectiveRateBps", "Effektivzins muss zwischen 0 und 100 % liegen.")
            }
            val finalPayment = debt.finalPaymentCents?.let {
                Validation.nonNegativeCents(it, "debts.$idx.finalPaymentCents").getOrThrow()
            }
            val special = debt.specialRepaymentYearlyCents?.let {
                Validation.nonNegativeCents(it, "debts.$idx.specialRepaymentYearlyCents").getOrThrow()
            }
            val termIssues = Amortization.validateTerms(
                LoanTermsInput(
                    principalCents = principal,
                    nominalRateBps = debt.nominalRateBps,
                    monthlyPaymentCents = payment,
                    firstPaymentDay = debt.firstPaymentDay,
                    paymentCount = debt.paymentCount,
                    finalPaymentCents = finalPayment,
                    specialRepaymentYearlyCents = special,
                ),
            )
            if (termIssues.isNotEmpty()) {
                throw Validation.ValidationException("debts.$idx.terms", termIssues.first())
            }
            val note = Validation.optionalText(debt.note, "debts.$idx.note", Validation.MAX_NOTE_LENGTH, allowNewlines = true).getOrThrow()
            val order = Validation.orderValue(debt.order, "debts.$idx.order").getOrThrow()
            debt.copy(
                id = id,
                lender = lender,
                principalCents = principal,
                monthlyPaymentCents = payment,
                finalPaymentCents = finalPayment,
                specialRepaymentYearlyCents = special,
                note = note,
                order = order,
            )
        }
        val debtIds = cleanDebts.map { it.id }.toSet()
        if (debtIds.size != cleanDebts.size) {
            throw Validation.ValidationException("debts", "Doppelte Kredit-IDs in der Sicherungsdatei.")
        }

        val seenDebtDays = HashSet<Pair<String, CalendarDay>>()
        val cleanDebtBalances = snapshot.debtBalances.mapIndexed { idx, entry ->
            val debtId = Validation.requiredText(entry.debtId, "debtBalances.$idx.debtId", 128).getOrThrow()
            if (debtId !in debtIds) {
                throw Validation.ValidationException("debtBalances.$idx.debtId", "Kreditstand verweist auf unbekannten Kredit.")
            }
            if (!seenDebtDays.add(debtId to entry.day)) {
                throw Validation.ValidationException("debtBalances.$idx.day", "Doppelter Kreditstand für denselben Tag.")
            }
            val balance = Validation.nonNegativeCents(entry.balanceCents, "debtBalances.$idx.balanceCents").getOrThrow()
            val payoff = entry.payoffQuoteCents?.let {
                Validation.nonNegativeCents(it, "debtBalances.$idx.payoffQuoteCents").getOrThrow()
            }
            entry.copy(debtId = debtId, balanceCents = balance, payoffQuoteCents = payoff)
        }

        val cleanMembers = snapshot.householdMembers.mapIndexed { idx, member ->
            val id = Validation.requiredText(member.id, "householdMembers.$idx.id", 128).getOrThrow()
            val label = Validation.requiredText(member.label, "householdMembers.$idx.label", Validation.MAX_NAME_LENGTH).getOrThrow()
            if (member.dailyKcal !in 1..Validation.MAX_KCAL) {
                throw Validation.ValidationException("householdMembers.$idx.dailyKcal", "Kalorienziel muss zwischen 1 und ${Validation.MAX_KCAL} kcal liegen.")
            }
            member.copy(id = id, label = label)
        }
        if (cleanMembers.map { it.id }.toSet().size != cleanMembers.size) {
            throw Validation.ValidationException("householdMembers", "Doppelte Haushalts-IDs in der Sicherungsdatei.")
        }

        val cleanTransactions = snapshot.transactions.mapIndexed { idx, tx ->
            val id = Validation.requiredText(tx.id, "transactions.$idx.id", 128).getOrThrow()
            val amount = Validation.positiveCents(tx.amountCents, "transactions.$idx.amountCents").getOrThrow()
            val merchant = Validation.requiredText(tx.merchant, "transactions.$idx.merchant", Validation.MAX_NAME_LENGTH).getOrThrow()
            val category = Validation.requiredText(tx.category, "transactions.$idx.category", Validation.MAX_CATEGORY_LENGTH).getOrThrow()
            val dedupeHash = Validation.requiredText(tx.dedupeHash, "transactions.$idx.dedupeHash", 128).getOrThrow()
            val accountId = Validation.optionalText(tx.accountId, "transactions.$idx.accountId", 128).getOrThrow()
            if (accountId != null && accountId !in accountIds) {
                throw Validation.ValidationException("transactions.$idx.accountId", "Buchung verweist auf unbekanntes Konto.")
            }
            val note = Validation.optionalText(tx.note, "transactions.$idx.note", Validation.MAX_NOTE_LENGTH, allowNewlines = true).getOrThrow()
            tx.copy(
                id = id,
                amountCents = amount,
                merchant = merchant,
                category = category,
                dedupeHash = dedupeHash,
                accountId = accountId,
                note = note,
            )
        }
        if (cleanTransactions.map { it.id }.toSet().size != cleanTransactions.size) {
            throw Validation.ValidationException("transactions", "Doppelte Buchungs-IDs in der Sicherungsdatei.")
        }
        if (cleanTransactions.map { it.dedupeHash }.toSet().size != cleanTransactions.size) {
            throw Validation.ValidationException("transactions", "Doppelte Prüfsummen bei Buchungen in der Sicherungsdatei.")
        }

        val cleanMerchantRules = snapshot.merchantRules.mapIndexed { idx, rule ->
            val rawPattern = Validation.requiredText(rule.merchantPattern, "merchantRules.$idx.merchantPattern", Validation.MAX_NAME_LENGTH).getOrThrow()
            val normalizedPattern = SpendingKern.normalizeMerchantPattern(rawPattern)
            if (normalizedPattern.isEmpty()) {
                throw Validation.ValidationException("merchantRules.$idx.merchantPattern", "Händler-Muster darf nicht leer sein.")
            }
            val category = Validation.requiredText(rule.category, "merchantRules.$idx.category", Validation.MAX_CATEGORY_LENGTH).getOrThrow()
            rule.copy(merchantPattern = normalizedPattern, category = category)
        }
        if (cleanMerchantRules.map { it.merchantPattern }.toSet().size != cleanMerchantRules.size) {
            throw Validation.ValidationException("merchantRules", "Doppelte Händler-Regeln in der Sicherungsdatei.")
        }

        return snapshot.copy(
            settings = cleanSettings,
            accounts = cleanAccounts,
            accountBalances = cleanAccountBalances,
            pockets = cleanPockets,
            pocketBalances = cleanPocketBalances,
            budgetItems = cleanBudgetItems,
            debts = cleanDebts,
            debtBalances = cleanDebtBalances,
            householdMembers = cleanMembers,
            transactions = cleanTransactions,
            merchantRules = cleanMerchantRules,
        )
    }
}
