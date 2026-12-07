package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.Metric
import app.kiumu.accura.data.model.MetricKind
import app.kiumu.accura.data.model.MetricStatus
import app.kiumu.accura.data.model.MetricUnit
import app.kiumu.accura.data.model.Step
import app.kiumu.accura.data.model.StepOp
import java.time.LocalDate

object MetricFactory {

    fun metric(
        key: String,
        unit: MetricUnit,
        kind: MetricKind,
        today: LocalDate,
        value: Long? = null,
        day: LocalDate? = null,
        status: MetricStatus,
        reason: String? = null,
        oldestDataDay: LocalDate? = null,
        steps: List<Step> = emptyList(),
    ): Metric = Metric(
        key = key,
        unit = unit,
        kind = kind,
        value = value,
        day = day,
        status = status,
        reason = reason,
        dataAgeDays = oldestDataDay?.let { Freshness.ageInDays(it, today) },
        oldestDataDay = oldestDataDay,
        steps = steps,
    )

    fun unavailable(
        key: String,
        unit: MetricUnit,
        kind: MetricKind,
        reason: String,
        today: LocalDate,
        steps: List<Step> = emptyList(),
    ): Metric = metric(
        key = key,
        unit = unit,
        kind = kind,
        today = today,
        status = MetricStatus.UNAVAILABLE,
        reason = reason,
        steps = steps,
    )

    fun olderDay(a: LocalDate?, b: LocalDate?): LocalDate? = when {
        a == null -> b
        b == null -> a
        !a.isAfter(b) -> a
        else -> b
    }

    object Steps {
        fun start(label: String, cents: Long? = null, bps: Int? = null, count: Int? = null, day: LocalDate? = null) =
            Step(StepOp.START, label, cents, bps, count, day)

        fun plus(label: String, cents: Long? = null, bps: Int? = null, count: Int? = null, day: LocalDate? = null) =
            Step(StepOp.PLUS, label, cents, bps, count, day)

        fun minus(label: String, cents: Long? = null, bps: Int? = null, count: Int? = null, day: LocalDate? = null) =
            Step(StepOp.MINUS, label, cents, bps, count, day)

        fun result(label: String, cents: Long? = null, bps: Int? = null, count: Int? = null, day: LocalDate? = null) =
            Step(StepOp.RESULT, label, cents, bps, count, day)

        fun note(label: String, cents: Long? = null, bps: Int? = null, count: Int? = null, day: LocalDate? = null) =
            Step(StepOp.NOTE, label, cents, bps, count, day)
    }
}
