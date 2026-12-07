package app.kiumu.accura.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "user_settings")
data class UserSettingsEntity(
    @PrimaryKey val id: String = SINGLETON_ID,
    val homeTimeZone: String = "Europe/Berlin",
    val monthlyIncomeCents: Long? = null,
    val salaryDay: Int? = null,
    val createdAtEpochMs: Long,
) {
    companion object {
        const val SINGLETON_ID = "local"
    }
}

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val sortOrder: Int,
    val active: Boolean,
)

@Entity(
    tableName = "account_balances",
    indices = [
        Index(value = ["accountId", "day"], unique = true),
        Index(value = ["day"]),
    ],
)
data class AccountBalanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val accountId: String,
    val day: String,
    val balanceCents: Long,
    val recordedAtEpochMs: Long,
)

@Entity(
    tableName = "pockets",
    indices = [Index(value = ["accountId"])],
)
data class PocketEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val name: String,
    val sortOrder: Int,
    val active: Boolean,
)

@Entity(
    tableName = "pocket_balances",
    indices = [
        Index(value = ["pocketId", "day"], unique = true),
        Index(value = ["day"]),
    ],
)
data class PocketBalanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val pocketId: String,
    val day: String,
    val balanceCents: Long,
    val recordedAtEpochMs: Long,
)

@Entity(tableName = "budget_items")
data class BudgetItemEntity(
    @PrimaryKey val id: String,
    val label: String,
    val monthlyAmountCents: Long,
    val necessity: String,
    val kind: String,
    val category: String,
    val dueDay: Int?,
    val contractType: String?,
    val contractEndDay: String?,
    val noticePeriodDays: Int?,
    val noticePeriodMonths: Int?,
    val waivedHintAtEpochMs: Long?,
    val waivedHintFingerprint: String?,
    val note: String?,
    val sortOrder: Int,
    val active: Boolean,
)

@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey val id: String,
    val lender: String,
    val kind: String,
    val principalCents: Long,
    val nominalRateBps: Int,
    val effectiveRateBps: Int,
    val monthlyPaymentCents: Long,
    val firstPaymentDay: String,
    val paymentCount: Int,
    val finalPaymentCents: Long?,
    val specialRepaymentYearlyCents: Long?,
    val note: String?,
    val sortOrder: Int,
    val active: Boolean,
)

@Entity(
    tableName = "debt_balances",
    indices = [
        Index(value = ["debtId", "day"], unique = true),
        Index(value = ["day"]),
    ],
)
data class DebtBalanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val debtId: String,
    val day: String,
    val balanceCents: Long,
    val payoffQuoteCents: Long?,
    val recordedAtEpochMs: Long,
)

@Entity(tableName = "household_members")
data class HouseholdMemberEntity(
    @PrimaryKey val id: String,
    val label: String,
    val dailyKcal: Int,
    val active: Boolean,
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["day"]),
        Index(value = ["status"]),
        Index(value = ["dedupeHash"], unique = true),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val amountCents: Long,
    val direction: String,
    val merchant: String,
    val category: String,
    val day: String,
    val timestampMillis: Long,
    val source: String,
    val status: String,
    val dedupeHash: String,
    val accountId: String?,
    val note: String?,
)

@Entity(tableName = "merchant_rules")
data class MerchantRuleEntity(
    @PrimaryKey val merchantPattern: String,
    val category: String,
    val direction: String,
    val updatedAtEpochMs: Long,
)
