package app.kiumu.accura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kiumu.accura.DebugScenario
import app.kiumu.accura.DebugTools
import app.kiumu.accura.R
import app.kiumu.accura.StevenZone
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.FinanceRepository
import app.kiumu.accura.data.kern.RevolutNotificationParser
import app.kiumu.accura.ui.katalog.Abschnitt
import app.kiumu.accura.ui.katalog.Ansicht
import app.kiumu.accura.ui.katalog.Kachel
import app.kiumu.accura.ui.katalog.KatalogInhalt
import java.time.LocalDate
import kotlinx.coroutines.launch

private data class DebugRevolutSample(
    val labelRes: Int,
    val title: String,
    val text: String,
)

private val debugRevolutSamples = listOf(
    DebugRevolutSample(R.string.debug_revolut_sample_1, "Kartenzahlung", "Du hast 14,50 € bei REWE bezahlt"),
    DebugRevolutSample(R.string.debug_revolut_sample_2, "Card payment", "Paid €19.90 at Cinema"),
    DebugRevolutSample(R.string.debug_revolut_sample_3, "Geldeingang", "Du hast 250,00 € von Person A erhalten"),
    DebugRevolutSample(R.string.debug_revolut_sample_4, "Refund", "Refund of €12.99 from Buchladen"),
    DebugRevolutSample(R.string.debug_revolut_sample_5, "Kartenzahlung", "Du hast 14,50 € bei REWE bezahlt"),
)

/** Verstecktes Debug-Menü: Szenario/Beispieldaten wählen, Push-Simulator, darunter der Bausteinkatalog. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebugScreen(
    tools: DebugTools,
    modifier: Modifier = Modifier,
    repository: FinanceRepository? = null,
    today: LocalDate = LocalDate.now(),
    nowMillis: () -> Long = System::currentTimeMillis,
) {
    val current by tools.scenario.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirmLoadSample by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var simulatorStatus by remember { mutableStateOf<String?>(null) }
    val resultTemplate = stringResource(R.string.debug_revolut_result)

    suspend fun sendSamples(samples: List<DebugRevolutSample>) {
        val repo = repository ?: return
        val baseMs = nowMillis()
        var inserted = 0
        var duplicates = 0
        for (sample in samples) {
            val parsed = RevolutNotificationParser.parse(
                title = sample.title,
                text = sample.text,
                postTimeMillis = baseMs,
                zoneId = StevenZone,
            ) ?: continue
            val res = repo.ingestRevolutDraft(parsed)
            if (res is EditResult.Success) {
                if (res.value.inserted) inserted++ else duplicates++
            }
        }
        simulatorStatus = String.format(resultTemplate, inserted, duplicates)
    }

    Ansicht(banner = {}, modifier = modifier) {
        if (tools.supportsScenarios) {
            Abschnitt(stringResource(R.string.debug_scenario))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DebugScenario.entries.forEach { scenario ->
                    FilterChip(
                        selected = scenario == current,
                        onClick = { tools.select(scenario) },
                        label = { Text(stringResource(scenario.label())) },
                    )
                }
            }
        } else if (repository != null) {
            Abschnitt(stringResource(R.string.settings_sample_section))
            Button(
                onClick = { confirmLoadSample = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.settings_load_sample)) }
            OutlinedButton(
                onClick = { confirmClear = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.settings_clear_all)) }
        }
        if (repository != null) {
            Abschnitt(
                title = stringResource(R.string.debug_revolut_section),
                untertitel = stringResource(R.string.debug_revolut_subtitle),
            )
            Button(
                onClick = { scope.launch { sendSamples(debugRevolutSamples) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.debug_revolut_send_all)) }
            debugRevolutSamples.forEach { sample ->
                OutlinedButton(
                    onClick = { scope.launch { sendSamples(listOf(sample)) } },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(sample.labelRes)) }
            }
            simulatorStatus?.let { status ->
                Kachel(modifier = Modifier.fillMaxWidth()) {
                    Text(status, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        KatalogInhalt()
    }

    if (confirmLoadSample && repository != null) {
        AlertDialog(
            onDismissRequest = { confirmLoadSample = false },
            title = { Text(stringResource(R.string.settings_load_sample_confirm_title)) },
            text = { Text(stringResource(R.string.settings_load_sample_confirm_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLoadSample = false
                        scope.launch { repository.loadSampleData(today) }
                    },
                ) { Text(stringResource(R.string.action_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLoadSample = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (confirmClear && repository != null) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.settings_clear_confirm_title)) },
            text = { Text(stringResource(R.string.settings_clear_confirm_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        scope.launch { repository.clearAllData() }
                    },
                ) { Text(stringResource(R.string.action_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

private fun DebugScenario.label(): Int = when (this) {
    DebugScenario.STANDARD -> R.string.debug_standard
    DebugScenario.LEER -> R.string.debug_leer
    DebugScenario.NEGATIV -> R.string.debug_negativ
    DebugScenario.VERALTET -> R.string.debug_veraltet
    DebugScenario.OHNE_GEHALTSTAG -> R.string.debug_ohne_gehaltstag
    DebugScenario.OFFLINE_KOPIE -> R.string.debug_offline
    DebugScenario.LADEN -> R.string.debug_laden
    DebugScenario.FEHLER -> R.string.debug_fehler
}
