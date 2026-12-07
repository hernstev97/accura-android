package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.DebtKind
import app.kiumu.accura.data.model.Necessity
import java.time.LocalDate

data class StandInput(
    val day: LocalDate,
    val cents: Long,
    val recordedDay: LocalDate?,
)

data class AccountInput(
    val id: String,
    val name: String,
    val kind: AccountKind,
    val order: Int,
    val active: Boolean,
    val stand: StandInput?,
)

data class PocketInput(
    val id: String,
    val accountId: String,
    val name: String,
    val order: Int,
    val active: Boolean,
    val stand: StandInput?,
)

data class BudgetItemInput(
    val id: String,
    val label: String,
    val monthlyAmountCents: Long,
    val necessity: Necessity,
    val kind: BudgetKind,
    val category: String,
    val dueDay: Int?,
    val contractType: String?,
    val contractEndDay: String?,
    val noticePeriodDays: Int?,
    val noticePeriodMonths: Int?,
    val waivedHintFingerprint: String?,
    val order: Int,
    val active: Boolean,
)

data class LoanTermsInput(
    val principalCents: Long,
    val nominalRateBps: Int,
    val monthlyPaymentCents: Long,
    val firstPaymentDay: LocalDate,
    val paymentCount: Int,
    val finalPaymentCents: Long?,
    val specialRepaymentYearlyCents: Long?,
)

data class BankAnchorInput(
    val day: LocalDate,
    val balanceCents: Long,
    val payoffQuoteCents: Long?,
    val recordedDay: LocalDate?,
)

data class DebtInput(
    val id: String,
    val lender: String,
    val kind: DebtKind,
    val terms: LoanTermsInput,
    val effectiveRateBps: Int,
    val note: String?,
    val order: Int,
    val active: Boolean,
    val anchor: BankAnchorInput?,
)

data class FinanceInput(
    val today: LocalDate,
    val incomeCents: Long?,
    val salaryDay: Int?,
    val accounts: List<AccountInput>,
    val pockets: List<PocketInput>,
    val budgetItems: List<BudgetItemInput>,
    val debts: List<DebtInput>,
)

fun <T> List<T>.sortByOrder(orderOf: (T) -> Int, idOf: (T) -> String): List<T> =
    sortedWith(compareBy(orderOf, idOf))
