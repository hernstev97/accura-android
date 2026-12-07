package app.kiumu.accura.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.kiumu.accura.R
import app.kiumu.accura.data.ViewState
import app.kiumu.accura.data.model.Cancellation
import app.kiumu.accura.data.model.CancellationState
import app.kiumu.accura.data.model.Hint
import app.kiumu.accura.data.model.HintItem
import app.kiumu.accura.data.model.HintItemStatus
import app.kiumu.accura.data.model.HintStatus
import app.kiumu.accura.data.model.HintType
import app.kiumu.accura.data.model.HintsModel
import app.kiumu.accura.data.model.Metric
import app.kiumu.accura.data.model.MetricKind
import app.kiumu.accura.data.model.MetricStatus
import app.kiumu.accura.data.model.MetricUnit
import app.kiumu.accura.ui.format.formatCents
import app.kiumu.accura.ui.format.formatDay
import app.kiumu.accura.ui.katalog.Abschnitt
import app.kiumu.accura.ui.katalog.Ansicht
import app.kiumu.accura.ui.katalog.Betrag
import app.kiumu.accura.ui.katalog.EinsparHinweisKarte
import app.kiumu.accura.ui.katalog.Kachel
import app.kiumu.accura.ui.katalog.Kopfzeile
import app.kiumu.accura.ui.katalog.Leerzustand
import app.kiumu.accura.ui.katalog.LightbulbIcon
import app.kiumu.accura.ui.katalog.Marke
import app.kiumu.accura.ui.katalog.SoGerechnet
import app.kiumu.accura.ui.katalog.Tone
import app.kiumu.accura.ui.katalog.ViewStateHost
import app.kiumu.accura.ui.katalog.aufklappen
import app.kiumu.accura.ui.katalog.zuklappen
import app.kiumu.accura.ui.theme.Raster
import java.time.LocalDate

/**
 * Einspar-Hinweise nach Phase 3 & Audit 20.10.:
 * - Abos und Verträge mit Jahresbetrag, Gruppen gleicher Art und Kündigungstermin (§§ 187, 188 BGB)
 * - Niedrige Notwendigkeit (Optional & Unnötig; „Sinnvoll“ zählt nicht mit)
 * - „Bewusst so“ je Posten oder ganzem Hinweis, kommt bei Betragsänderung automatisch zurück.
 */
@Composable
fun HinweiseScreen(
    state: ViewState<HintsModel>,
    onRetry: () -> Unit,
    onSetWaived: (budgetItemId: String, waived: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    ViewStateHost(
        state = state,
        onRetry = onRetry,
        modifier = modifier,
        empty = {
            Leerzustand(
                title = stringResource(R.string.hints_empty_title),
                text = stringResource(R.string.hints_empty_text),
            )
        },
    ) { model, banner ->
        HinweiseContent(model = model, banner = banner, onSetWaived = onSetWaived)
    }
}

@Composable
private fun HinweiseContent(
    model: HintsModel,
    banner: @Composable () -> Unit,
    onSetWaived: (budgetItemId: String, waived: Boolean) -> Unit,
) {
    Ansicht(banner) {
        Kopfzeile(
            titel = stringResource(R.string.hints_title),
            untertitel = stringResource(R.string.hints_subtitle),
        )
        if (model.hints.isEmpty()) {
            Leerzustand(
                title = stringResource(R.string.hints_empty_title),
                text = stringResource(R.string.hints_empty_text),
            )
            return@Ansicht
        }
        if (model.hints.size > 1) {
            Text(
                stringResource(R.string.hints_note_overlap),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        model.hints.forEach { hint ->
            HinweisSektion(hint = hint, today = model.today, onSetWaived = onSetWaived)
        }
    }
}

@Composable
private fun HinweisSektion(
    hint: Hint,
    today: LocalDate,
    onSetWaived: (budgetItemId: String, waived: Boolean) -> Unit,
) {
    val titel = stringResource(
        when (hint.type) {
            HintType.SUBSCRIPTIONS -> R.string.hints_type_subscriptions
            HintType.LOW_NECESSITY -> R.string.hints_type_low_necessity
        },
    )
    val openItems = hint.items.filter { it.status != HintItemStatus.WAIVED }
    val waivedItems = hint.items.filter { it.status == HintItemStatus.WAIVED }
    val metric = Metric(
        key = "hint_${hint.type.name}",
        unit = MetricUnit.CENTS,
        kind = MetricKind.PLANNED,
        value = hint.monthlyCents,
        status = MetricStatus.OK,
        steps = hint.steps,
    )

    Abschnitt(titel)
    if (hint.status == HintStatus.OPEN) {
        EinsparHinweisKarte(
            title = titel,
            text = hint.reason,
            monthlyCents = hint.monthlyCents,
            yearlyCents = hint.yearlyCents,
            onBewusstSo = {
                openItems.forEach { onSetWaived(it.id, true) }
            },
            rechenweg = metric,
        )
    } else {
        Kachel(modifier = Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(LightbulbIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(hint.reason, style = MaterialTheme.typography.bodyMedium)
            }
            SoGerechnet(metric)
        }
    }

    if (hint.sameTypeGroups.isNotEmpty()) {
        hint.sameTypeGroups.forEach { group ->
            Kachel(modifier = Modifier.fillMaxWidth(), tone = Tone.Reserve, betont = false) {
                Text(
                    stringResource(R.string.hints_same_type_title, group.contractType),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(
                        R.string.hints_same_type_body,
                        formatCents(group.monthlyCents),
                        formatCents(group.yearlyCents),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }

    openItems.forEach { item ->
        HinweisPostenKarte(
            item = item,
            today = today,
            onSetWaived = { waived -> onSetWaived(item.id, waived) },
        )
    }

    if (waivedItems.isNotEmpty()) {
        var showWaived by rememberSaveable(hint.type.name) { mutableStateOf(false) }
        val waivedStateText = stringResource(if (showWaived) R.string.state_expanded else R.string.state_collapsed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { showWaived = !showWaived }
                .semantics { stateDescription = waivedStateText },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.hints_waived_section, waivedItems.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(if (showWaived) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
        }
        AnimatedVisibility(visible = showWaived, enter = aufklappen(), exit = zuklappen()) {
            Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng)) {
                waivedItems.forEach { item ->
                    HinweisPostenKarte(
                        item = item,
                        today = today,
                        onSetWaived = { waived -> onSetWaived(item.id, waived) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HinweisPostenKarte(
    item: HintItem,
    today: LocalDate,
    onSetWaived: (Boolean) -> Unit,
) {
    val waived = item.status == HintItemStatus.WAIVED
    Kachel(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.label, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(item.category, item.contractType).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Betrag(item.monthlyCents, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.hint_per_year, formatCents(item.yearlyCents)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FlowRow(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Marke(stringResource(item.necessity.labelResource()))
            if (item.status == HintItemStatus.REOPENED) {
                Marke(stringResource(R.string.hints_status_reopened))
            }
        }
        item.cancellation?.let { cancel ->
            Text(
                cancellationText(cancel, today),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (waived) {
            OutlinedButton(
                onClick = { onSetWaived(false) },
                modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.hints_unwaive)) }
        } else {
            FilledTonalButton(
                onClick = { onSetWaived(true) },
                modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.hint_waive)) }
        }
    }
}

@Composable
private fun cancellationText(cancel: Cancellation, today: LocalDate): String = when (cancel.state) {
    CancellationState.OPEN -> {
        val last = cancel.lastNoticeDay
        val days = cancel.daysUntilLastNoticeDay
        when {
            last == null -> cancel.reason.orEmpty()
            days == 0 -> stringResource(R.string.hints_cancellation_today, formatDay(last, today))
            days != null -> stringResource(
                R.string.hints_cancellation_days,
                formatDay(last, today),
                pluralStringResource(R.plurals.days_in, days, days),
            )
            else -> stringResource(R.string.hints_cancellation_open, formatDay(last, today))
        }
    }
    CancellationState.PASSED -> {
        val last = cancel.lastNoticeDay
        if (last != null) {
            stringResource(R.string.hints_cancellation_passed, formatDay(last, today))
        } else {
            cancel.reason.orEmpty()
        }
    }
    CancellationState.INCOMPLETE, CancellationState.INVALID -> cancel.reason.orEmpty()
}
