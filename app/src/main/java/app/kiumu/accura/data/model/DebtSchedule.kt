@file:UseSerializers(CalendarDaySerializer::class)

package app.kiumu.accura.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

@Serializable
enum class ScheduleRowState {
    @SerialName("paid") PAID,
    @SerialName("upcoming") UPCOMING,
}

@Serializable
data class DebtScheduleRow(
    val index: Int,
    val day: CalendarDay,
    val paymentCents: Long,
    val interestCents: Long,
    val principalCents: Long,
    val specialCents: Long,
    val balanceAfterCents: Long,
    val state: ScheduleRowState,
)

/** Antwort von `views:debtSchedule`. */
@Serializable
data class DebtScheduleModel(
    val today: CalendarDay,
    val debtId: String,
    val lender: String,
    val rows: List<DebtScheduleRow>,
    val residualCents: Long,
    val totalInterestCents: Long,
    val warnings: List<ScheduleWarning>,
)
