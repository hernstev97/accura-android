package app.kiumu.accura.data

import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.DebtKind
import app.kiumu.accura.data.model.EditableAccount
import app.kiumu.accura.data.model.EditableBudgetItem
import app.kiumu.accura.data.model.EditableDebt
import app.kiumu.accura.data.model.EditableDebtStand
import app.kiumu.accura.data.model.EditableHouseholdMember
import app.kiumu.accura.data.model.EditablePocket
import app.kiumu.accura.data.model.EditableSettings
import app.kiumu.accura.data.model.EditableStand
import app.kiumu.accura.data.model.Necessity
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionSource
import app.kiumu.accura.data.model.TransactionStatus
import app.kiumu.accura.data.model.TransactionView
import java.time.LocalDate

enum class EditErrorCode {
    CONFLICT,
    DATE_CONFLICT,
    INVALID_ARGUMENT,
    HAS_ACTIVE_POCKETS,
    ACCOUNT_ARCHIVED,
    NOT_CONNECTED,
    UNKNOWN,
}

data class ConflictItem(
    val entity: String,
    val id: String?,
    val description: String,
)

sealed interface EditResult<out T> {
    data class Success<T>(val value: T) : EditResult<T>
    data class Failure(
        val code: EditErrorCode,
        val field: String? = null,
        val message: String? = null,
        val conflicts: List<ConflictItem> = emptyList(),
    ) : EditResult<Nothing>
}

data class UpdateSettingsRequest(
    val monthlyIncomeCents: Long?,
    val salaryDay: Int?,
    val homeTimeZone: String = "Europe/Berlin",
    val expected: EditableSettings? = null,
)

data class AccountInputRequest(
    val id: String? = null,
    val name: String,
    val kind: AccountKind,
    val order: Int? = null,
    val expected: EditableAccount? = null,
)

data class PocketInputRequest(
    val id: String? = null,
    val accountId: String,
    val name: String,
    val order: Int? = null,
    val expected: EditablePocket? = null,
)

data class BudgetItemInputRequest(
    val id: String? = null,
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
    val order: Int? = null,
    val expected: EditableBudgetItem? = null,
)

data class DebtInputRequest(
    val id: String? = null,
    val lender: String,
    val kind: DebtKind,
    val principalCents: Long,
    val nominalRateBps: Int,
    val effectiveRateBps: Int,
    val monthlyPaymentCents: Long,
    val firstPaymentDay: LocalDate,
    val paymentCount: Int,
    val finalPaymentCents: Long? = null,
    val specialRepaymentYearlyCents: Long? = null,
    val note: String? = null,
    val order: Int? = null,
    val expected: EditableDebt? = null,
)

data class HouseholdMemberInputRequest(
    val id: String? = null,
    val label: String,
    val dailyKcal: Int,
    val expected: EditableHouseholdMember? = null,
)

data class AccountStandEntry(
    val id: String,
    val balanceCents: Long? = null,
    val unchanged: Boolean = false,
    val expected: EditableStand? = null,
)

data class DebtStandEntry(
    val id: String,
    val balanceCents: Long,
    val payoffQuoteCents: Long? = null,
    val expected: EditableDebtStand? = null,
)

data class RecordStandsRequest(
    val day: LocalDate,
    val accounts: List<AccountStandEntry> = emptyList(),
    val pockets: List<AccountStandEntry> = emptyList(),
    val debts: List<DebtStandEntry> = emptyList(),
)

data class StandRecordSummary(
    val day: LocalDate,
    val count: Int,
)

data class TransactionInputRequest(
    val id: String? = null,
    val amountCents: Long,
    val direction: TransactionDirection,
    val merchant: String,
    val category: String,
    val day: LocalDate,
    val timestampMillis: Long? = null,
    val source: TransactionSource = TransactionSource.MANUAL,
    val status: TransactionStatus = TransactionStatus.CONFIRMED,
    val accountId: String? = null,
    val note: String? = null,
    val saveMerchantRule: Boolean = false,
    val expected: TransactionView? = null,
)

data class ConfirmDraftRequest(
    val transactionId: String,
    val category: String,
    val direction: TransactionDirection? = null,
    val merchant: String? = null,
    val saveMerchantRule: Boolean = false,
)

data class RevolutIngestResult(
    val transactionId: String?,
    val inserted: Boolean,
)

data class CsvImportItem(
    val amountCents: Long,
    val direction: TransactionDirection,
    val merchant: String,
    val category: String,
    val day: LocalDate,
    val timestampMillis: Long,
    val dedupeHash: String,
    val accountId: String? = null,
    val note: String? = null,
    val status: TransactionStatus = TransactionStatus.CONFIRMED,
)

data class CsvImportRequest(
    val items: List<CsvImportItem>,
    val saveMerchantRules: Boolean = false,
)

data class CsvImportSummary(
    val insertedCount: Int,
    val skippedDuplicateCount: Int,
)
