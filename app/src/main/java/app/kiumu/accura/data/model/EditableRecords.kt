@file:UseSerializers(CalendarDaySerializer::class)

package app.kiumu.accura.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** Bearbeitbare Stammdaten (Spiegel von `records:list`). Enthält auch archivierte Einträge. */
@Serializable
data class EditableSettings(
    val monthlyIncomeCents: Long? = null,
    val salaryDay: Int? = null,
    val homeTimeZone: String = "Europe/Berlin",
)

@Serializable
data class EditableStand(
    val day: CalendarDay,
    val balanceCents: Long,
)

@Serializable
data class EditableDebtStand(
    val day: CalendarDay,
    val balanceCents: Long,
    val payoffQuoteCents: Long? = null,
)

@Serializable
data class EditableAccount(
    val id: String,
    val name: String,
    val kind: AccountKind,
    val order: Int,
    val active: Boolean,
    val stand: EditableStand? = null,
)

@Serializable
data class EditablePocket(
    val id: String,
    val accountId: String,
    val name: String,
    val order: Int,
    val active: Boolean,
    val stand: EditableStand? = null,
)

@Serializable
data class EditableBudgetItem(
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
    val waivedHintAtEpochMs: Long? = null,
    val waivedHintFingerprint: String? = null,
    val order: Int,
    val active: Boolean,
)

@Serializable
data class EditableDebt(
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
    val stand: EditableDebtStand? = null,
)

@Serializable
data class EditableHouseholdMember(
    val id: String,
    val label: String,
    val dailyKcal: Int,
    val active: Boolean,
)

@Serializable
data class EditableRecords(
    val settings: EditableSettings? = null,
    val accounts: List<EditableAccount> = emptyList(),
    val pockets: List<EditablePocket> = emptyList(),
    val budgetItems: List<EditableBudgetItem> = emptyList(),
    val debts: List<EditableDebt> = emptyList(),
    val householdMembers: List<EditableHouseholdMember> = emptyList(),
    val transactions: List<TransactionView> = emptyList(),
    val merchantRules: List<MerchantRuleView> = emptyList(),
)
