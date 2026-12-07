package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.Hint
import app.kiumu.accura.data.model.HintItem
import app.kiumu.accura.data.model.HintItemStatus
import app.kiumu.accura.data.model.HintStatus
import app.kiumu.accura.data.model.HintType
import app.kiumu.accura.data.model.HintsModel
import app.kiumu.accura.data.model.Necessity
import app.kiumu.accura.data.model.SameTypeGroup
import app.kiumu.accura.data.model.Step
import java.time.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * Einspar-Hinweise (Phase 3 + Audit 20.10. #9):
 * - Abos und Verträge: Kategorie „abo“ oder „vertrag“ (Groß-/Kleinschreibung und Randleerzeichen egal)
 * - Niedrige Notwendigkeit: `OPTIONAL` und `UNNECESSARY` („Sinnvoll“ / `WORTHWHILE` zählt NICHT mit!)
 * - „Bewusst so“ speichert den Fingerabdruck; ändert sich Betrag, Notwendigkeit, Art, Kategorie
 *   oder Vertragsfrist, erscheint der Posten automatisch wieder als `REOPENED`.
 */
object HintsKern {

    val SUBSCRIPTION_CATEGORIES = setOf("abo", "vertrag")
    val LOW_NECESSITIES = setOf(Necessity.OPTIONAL, Necessity.UNNECESSARY)
    const val MONTHS_PER_YEAR = 12

    fun yearlyCents(monthlyCents: Long): Long = Math.multiplyExact(monthlyCents, MONTHS_PER_YEAR.toLong())

    fun hintFingerprint(item: BudgetItemInput): String {
        fun strOrNull(v: String?) = if (v == null) JsonNull else JsonPrimitive(v)
        fun intOrNull(v: Int?) = if (v == null) JsonNull else JsonPrimitive(v)
        val kindWire = when (item.kind) {
            BudgetKind.EXPENSE -> "expense"
            BudgetKind.RESERVE -> "reserve"
        }
        val necessityWire = when (item.necessity) {
            Necessity.ESSENTIAL -> "essential"
            Necessity.NECESSARY -> "necessary"
            Necessity.WORTHWHILE -> "worthwhile"
            Necessity.OPTIONAL -> "optional"
            Necessity.UNNECESSARY -> "unnecessary"
        }
        return JsonArray(
            listOf(
                JsonPrimitive(1),
                JsonPrimitive(item.monthlyAmountCents),
                JsonPrimitive(necessityWire),
                JsonPrimitive(kindWire),
                JsonPrimitive(item.category),
                strOrNull(item.contractType),
                strOrNull(item.contractEndDay),
                intOrNull(item.noticePeriodDays),
                intOrNull(item.noticePeriodMonths),
            ),
        ).toString()
    }

    fun itemStatus(item: BudgetItemInput): HintItemStatus {
        val fp = item.waivedHintFingerprint ?: return HintItemStatus.OPEN
        return if (fp == hintFingerprint(item)) HintItemStatus.WAIVED else HintItemStatus.REOPENED
    }

    private fun HintItem.counts(): Boolean = status != HintItemStatus.WAIVED

    private fun normalize(text: String): String = text.trim().lowercase()

    fun isSubscription(item: BudgetItemInput): Boolean = normalize(item.category) in SUBSCRIPTION_CATEGORIES

    private fun contractTypeOf(item: BudgetItemInput): String? =
        item.contractType?.trim()?.takeIf { it.isNotEmpty() }

    private fun compareForHints(): Comparator<BudgetItemInput> =
        compareByDescending<BudgetItemInput> { Necessity.entries.indexOf(it.necessity) }
            .thenByDescending { it.monthlyAmountCents }
            .thenBy { it.order }
            .thenBy { it.id }

    private fun hintItems(items: List<BudgetItemInput>, today: LocalDate): List<HintItem> =
        items.sortedWith(compareForHints()).map { item ->
            HintItem(
                id = item.id,
                label = item.label,
                category = item.category,
                necessity = item.necessity,
                contractType = contractTypeOf(item),
                monthlyCents = item.monthlyAmountCents,
                yearlyCents = yearlyCents(item.monthlyAmountCents),
                status = itemStatus(item),
                cancellation = NoticeKern.cancellation(
                    contractEndDay = item.contractEndDay,
                    noticePeriodDays = item.noticePeriodDays,
                    noticePeriodMonths = item.noticePeriodMonths,
                    today = today,
                ),
            )
        }

    private fun sumSteps(
        items: List<HintItem>,
        monthLabel: String,
        yearLabel: String,
    ): Pair<List<Step>, Long> {
        val monthlyCents = Money.sumCents(items.filter { it.counts() }.map { it.monthlyCents })
        val stepsList = buildList {
            for (item in items) {
                if (item.counts()) {
                    add(MetricFactory.Steps.plus(item.label, cents = item.monthlyCents))
                } else {
                    add(MetricFactory.Steps.note("${item.label}: bewusst so, zählt nicht mit"))
                }
            }
            add(MetricFactory.Steps.result(monthLabel, cents = monthlyCents))
            add(MetricFactory.Steps.note("Monate im Jahr", count = MONTHS_PER_YEAR))
            add(MetricFactory.Steps.result(yearLabel, cents = yearlyCents(monthlyCents)))
        }
        return stepsList to monthlyCents
    }

    private fun sameTypeGroups(items: List<HintItem>): List<SameTypeGroup> {
        val groups = linkedMapOf<String, MutableList<HintItem>>()
        for (item in items) {
            if (!item.counts()) continue
            val type = item.contractType ?: continue
            groups.getOrPut(normalize(type)) { mutableListOf() } += item
        }
        return groups.values
            .filter { it.size > 1 }
            .mapNotNull { members ->
                val type = members.firstOrNull()?.contractType ?: return@mapNotNull null
                val monthly = Money.sumCents(members.map { it.monthlyCents })
                SameTypeGroup(
                    contractType = type,
                    itemIds = members.map { it.id },
                    monthlyCents = monthly,
                    yearlyCents = yearlyCents(monthly),
                )
            }
    }

    private fun subscriptionsHint(items: List<HintItem>): Hint {
        val groups = sameTypeGroups(items)
        val (sums, monthlyCents) = sumSteps(items, "Abos und Verträge im Monat", "Abos und Verträge im Jahr")
        val groupNotes = groups.map { group ->
            val labels = group.itemIds.map { id -> items.first { it.id == id }.label }
            MetricFactory.Steps.note(
                "Gleiche Art „${group.contractType}“: ${labels.joinToString(", ")}",
                count = group.itemIds.size,
            )
        }
        val noticeNotes = items.mapNotNull { item ->
            val lastDay = item.cancellation?.lastNoticeDay
            if (item.counts() && lastDay != null) {
                val prefix = if (item.cancellation.state == app.kiumu.accura.data.model.CancellationState.PASSED) {
                    "Letzter Kündigungstag vorbei: ${item.label}"
                } else {
                    "Letzter Kündigungstag: ${item.label}"
                }
                MetricFactory.Steps.note(prefix, day = lastDay)
            } else {
                null
            }
        }
        val status = if (items.any { it.counts() }) HintStatus.OPEN else HintStatus.WAIVED
        val reason = if (status == HintStatus.WAIVED) {
            "Alle Abos und Verträge sind als „bewusst so“ markiert."
        } else {
            val base = "Abos und Verträge laufen weiter, bis sie gekündigt werden. Aufs Jahr gerechnet sieht man, was sie zusammen kosten."
            if (groups.isEmpty()) {
                base
            } else {
                val quoted = groups.joinToString(", ") { "„${it.contractType}“" }
                "$base Mehrere Posten haben dieselbe Art: $quoted."
            }
        }
        return Hint(
            type = HintType.SUBSCRIPTIONS,
            status = status,
            reason = reason,
            monthlyCents = monthlyCents,
            yearlyCents = yearlyCents(monthlyCents),
            steps = sums + groupNotes + noticeNotes,
            items = items,
            sameTypeGroups = groups,
        )
    }

    private fun lowNecessityHint(items: List<HintItem>): Hint {
        val (sums, monthlyCents) = sumSteps(items, "Würde im Monat frei", "Würde im Jahr frei")
        val status = if (items.any { it.counts() }) HintStatus.OPEN else HintStatus.WAIVED
        val reason = if (status == HintStatus.WAIVED) {
            "Alle Posten der beiden unteren Notwendigkeitsstufen sind als „bewusst so“ markiert."
        } else {
            "Diese Posten stehen in den beiden unteren Notwendigkeitsstufen. Fielen sie weg, würde dieser Betrag frei."
        }
        return Hint(
            type = HintType.LOW_NECESSITY,
            status = status,
            reason = reason,
            monthlyCents = monthlyCents,
            yearlyCents = yearlyCents(monthlyCents),
            steps = sums,
            items = items,
            sameTypeGroups = emptyList(),
        )
    }

    fun buildHints(input: FinanceInput): HintsModel {
        val expenses = input.budgetItems.filter { it.active && it.kind == BudgetKind.EXPENSE }
        val subscriptions = hintItems(expenses.filter(::isSubscription), input.today)
        val low = hintItems(expenses.filter { it.necessity in LOW_NECESSITIES }, input.today)
        val hints = buildList {
            if (subscriptions.isNotEmpty()) add(subscriptionsHint(subscriptions))
            if (low.isNotEmpty()) add(lowNecessityHint(low))
        }
        return HintsModel(today = input.today, hints = hints)
    }
}
