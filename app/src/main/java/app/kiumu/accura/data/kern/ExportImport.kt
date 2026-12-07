@file:UseSerializers(CalendarDaySerializer::class)

package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.CalendarDay
import app.kiumu.accura.data.model.CalendarDaySerializer
import app.kiumu.accura.data.model.DebtKind
import app.kiumu.accura.data.model.Necessity
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.Json

const val EXPORT_FORMAT_VERSION = 1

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
)

object ExportCodec {
    val json: Json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = false
    }

    fun encode(snapshot: ExportSnapshot): String = json.encodeToString(ExportSnapshot.serializer(), snapshot)

    fun decode(raw: String): Result<ExportSnapshot> = runCatching {
        val snapshot = json.decodeFromString(ExportSnapshot.serializer(), raw)
        require(snapshot.formatVersion == EXPORT_FORMAT_VERSION) {
            "Nicht unterstützte Sicherungsversion (${snapshot.formatVersion})."
        }
        val accountIds = snapshot.accounts.map { it.id }.toSet()
        val pocketIds = snapshot.pockets.map { it.id }.toSet()
        val debtIds = snapshot.debts.map { it.id }.toSet()
        require(snapshot.pockets.all { it.accountId in accountIds }) { "Pocket verweist auf unbekanntes Konto." }
        require(snapshot.accountBalances.all { it.accountId in accountIds }) { "Kontostand verweist auf unbekanntes Konto." }
        require(snapshot.pocketBalances.all { it.pocketId in pocketIds }) { "Pocket-Stand verweist auf unbekanntes Pocket." }
        require(snapshot.debtBalances.all { it.debtId in debtIds }) { "Kreditstand verweist auf unbekannten Kredit." }
        snapshot
    }
}
