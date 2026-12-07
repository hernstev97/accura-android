@file:UseSerializers(CalendarDaySerializer::class)

package app.kiumu.accura.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

@Serializable
enum class HintType {
    @SerialName("subscriptions") SUBSCRIPTIONS,
    @SerialName("lowNecessity") LOW_NECESSITY,
}

@Serializable
enum class HintItemStatus {
    @SerialName("open") OPEN,
    @SerialName("waived") WAIVED,
    @SerialName("reopened") REOPENED,
}

@Serializable
enum class HintStatus {
    @SerialName("open") OPEN,
    @SerialName("waived") WAIVED,
}

@Serializable
enum class CancellationState {
    @SerialName("open") OPEN,
    @SerialName("passed") PASSED,
    @SerialName("incomplete") INCOMPLETE,
    @SerialName("invalid") INVALID,
}

@Serializable
data class Cancellation(
    val state: CancellationState,
    val contractEndDay: String? = null,
    val noticePeriodDays: Int? = null,
    val noticePeriodMonths: Int? = null,
    val lastNoticeDay: CalendarDay? = null,
    val daysUntilLastNoticeDay: Int? = null,
    val reason: String? = null,
)

@Serializable
data class HintItem(
    val id: String,
    val label: String,
    val category: String,
    val necessity: Necessity,
    val contractType: String? = null,
    val monthlyCents: Long,
    val yearlyCents: Long,
    val status: HintItemStatus,
    val cancellation: Cancellation? = null,
)

@Serializable
data class SameTypeGroup(
    val contractType: String,
    val itemIds: List<String>,
    val monthlyCents: Long,
    val yearlyCents: Long,
)

@Serializable
data class Hint(
    val type: HintType,
    val status: HintStatus,
    val reason: String,
    val monthlyCents: Long,
    val yearlyCents: Long,
    val steps: List<Step>,
    val items: List<HintItem>,
    val sameTypeGroups: List<SameTypeGroup> = emptyList(),
)

/** Antwort von `views:hints`. */
@Serializable
data class HintsModel(
    val today: CalendarDay,
    val hints: List<Hint>,
)
