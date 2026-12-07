package app.kiumu.accura.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kiumu.accura.R
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.FinanceRepository
import app.kiumu.accura.revolut.RevolutReaderController
import app.kiumu.accura.ui.katalog.Abschnitt
import app.kiumu.accura.ui.katalog.Ansicht
import app.kiumu.accura.ui.katalog.ExportIcon
import app.kiumu.accura.ui.katalog.GruppenZeileInnen
import app.kiumu.accura.ui.katalog.HinweisKarte
import app.kiumu.accura.ui.katalog.IconScheibe
import app.kiumu.accura.ui.katalog.ImportIcon
import app.kiumu.accura.ui.katalog.Kachel
import app.kiumu.accura.ui.katalog.Kopfzeile
import app.kiumu.accura.ui.katalog.ListenZeile
import app.kiumu.accura.ui.katalog.Listengruppe
import app.kiumu.accura.ui.katalog.NotificationsIcon
import app.kiumu.accura.ui.katalog.SettingsIcon
import app.kiumu.accura.ui.katalog.Tone
import app.kiumu.accura.ui.theme.Raster
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Einstellungen, lokale Datensicherung (JSON-Export & -Import per Storage Access Framework)
 * sowie anonyme Beispieldaten zum Testen von leeren und gefüllten Zuständen.
 */
@Composable
fun EinstellungenScreen(
    today: LocalDate,
    repository: FinanceRepository,
    showDebugEntry: Boolean,
    onOpenSetup: () -> Unit,
    onOpenManage: () -> Unit,
    onOpenDebug: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    revolutReader: RevolutReaderController? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    var confirmLoadSample by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val exportSuccess = stringResource(R.string.settings_export_success)
    val importSuccess = stringResource(R.string.settings_import_success)
    val sampleLoaded = stringResource(R.string.settings_sample_loaded)
    val clearedText = stringResource(R.string.settings_cleared)
    val exportFailed = stringResource(R.string.error_export_failed)
    val exportOpenFailed = stringResource(R.string.error_export_open_failed)
    val importReadFailed = stringResource(R.string.error_import_read_failed)
    val importFailed = stringResource(R.string.error_import_failed)

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            when (val res = repository.exportJson()) {
                is EditResult.Failure -> errorMessage = res.message ?: exportFailed
                is EditResult.Success -> {
                    val writeResult = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(res.value.toByteArray(StandardCharsets.UTF_8))
                            } ?: error(exportOpenFailed)
                        }
                    }
                    writeResult.fold(
                        onSuccess = {
                            errorMessage = null
                            onShowMessage(exportSuccess)
                        },
                        onFailure = { errorMessage = exportFailed },
                    )
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(StandardCharsets.UTF_8).readText()
                    } ?: error(importReadFailed)
                }
            }
            readResult.fold(
                onSuccess = {
                    errorMessage = null
                    pendingImportJson = it
                },
                onFailure = { errorMessage = importReadFailed },
            )
        }
    }

    Ansicht(banner = {}, modifier = modifier) {
        Kopfzeile(
            titel = stringResource(R.string.settings_title),
            untertitel = null,
        )
        if (errorMessage != null) {
            HinweisKarte(title = stringResource(R.string.error_title), text = errorMessage.orEmpty())
        }
        Kachel(modifier = Modifier.fillMaxWidth(), tone = Tone.Neutral, betont = false) {
            Text(stringResource(R.string.settings_local_title), style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.settings_local_text), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        }

        Abschnitt(stringResource(R.string.settings_actions_section))
        Listengruppe {
            zeile {
                ListenZeile(
                    title = stringResource(R.string.menu_setup),
                    leading = { IconScheibe(SettingsIcon, Tone.Neutral) },
                    innen = GruppenZeileInnen,
                    onClick = onOpenSetup,
                    onClickLabel = stringResource(R.string.menu_setup),
                )
            }
            zeile {
                ListenZeile(
                    title = stringResource(R.string.menu_manage),
                    leading = { IconScheibe(SettingsIcon, Tone.Neutral) },
                    innen = GruppenZeileInnen,
                    onClick = onOpenManage,
                    onClickLabel = stringResource(R.string.menu_manage),
                )
            }
        }

        if (revolutReader != null) {
            RevolutListenerSection(revolutReader)
        }

        Abschnitt(stringResource(R.string.settings_backup_section))
        Listengruppe {
            zeile {
                ListenZeile(
                    title = stringResource(R.string.settings_export_title),
                    supporting = stringResource(R.string.settings_export_text),
                    leading = { IconScheibe(ExportIcon, Tone.Reserve) },
                    innen = GruppenZeileInnen,
                    onClick = { exportLauncher.launch("accura-sicherung-$today.json") },
                    onClickLabel = stringResource(R.string.settings_export_title),
                )
            }
            zeile {
                ListenZeile(
                    title = stringResource(R.string.settings_import_title),
                    supporting = stringResource(R.string.settings_import_text),
                    leading = { IconScheibe(ImportIcon, Tone.Reserve) },
                    innen = GruppenZeileInnen,
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                    onClickLabel = stringResource(R.string.settings_import_title),
                )
            }
        }

        Abschnitt(stringResource(R.string.settings_reset_section))
        Listengruppe {
            zeile {
                ListenZeile(
                    title = stringResource(R.string.settings_clear_all),
                    supporting = stringResource(R.string.settings_clear_all_text),
                    innen = GruppenZeileInnen,
                    onClick = { confirmClear = true },
                    onClickLabel = stringResource(R.string.settings_clear_all),
                )
            }
        }

        if (showDebugEntry) {
            Abschnitt(stringResource(R.string.settings_sample_section))
            Listengruppe {
                zeile {
                    ListenZeile(
                        title = stringResource(R.string.settings_load_sample),
                        supporting = stringResource(R.string.settings_load_sample_text),
                        innen = GruppenZeileInnen,
                        onClick = { confirmLoadSample = true },
                        onClickLabel = stringResource(R.string.settings_load_sample),
                    )
                }
            }

            Abschnitt(stringResource(R.string.menu_debug))
            Listengruppe {
                zeile {
                    ListenZeile(
                        title = stringResource(R.string.menu_debug),
                        innen = GruppenZeileInnen,
                        onClick = onOpenDebug,
                        onClickLabel = stringResource(R.string.menu_debug),
                    )
                }
            }
        }
    }

    val importPayload = pendingImportJson
    if (importPayload != null) {
        AlertDialog(
            onDismissRequest = { pendingImportJson = null },
            title = { Text(stringResource(R.string.settings_import_confirm_title)) },
            text = { Text(stringResource(R.string.settings_import_confirm_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImportJson = null
                        scope.launch {
                            when (val res = repository.importJson(importPayload)) {
                                is EditResult.Success -> {
                                    errorMessage = null
                                    onShowMessage(importSuccess)
                                }
                                is EditResult.Failure -> errorMessage = res.message ?: importFailed
                            }
                        }
                    },
                ) { Text(stringResource(R.string.action_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportJson = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (confirmLoadSample) {
        AlertDialog(
            onDismissRequest = { confirmLoadSample = false },
            title = { Text(stringResource(R.string.settings_load_sample_confirm_title)) },
            text = { Text(stringResource(R.string.settings_load_sample_confirm_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLoadSample = false
                        scope.launch {
                            when (val res = repository.loadSampleData(today)) {
                                is EditResult.Success -> {
                                    errorMessage = null
                                    onShowMessage(sampleLoaded)
                                }
                                is EditResult.Failure -> errorMessage = res.message ?: importFailed
                            }
                        }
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

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.settings_clear_confirm_title)) },
            text = { Text(stringResource(R.string.settings_clear_confirm_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        scope.launch {
                            when (val res = repository.clearAllData()) {
                                is EditResult.Success -> {
                                    errorMessage = null
                                    onShowMessage(clearedText)
                                }
                                is EditResult.Failure -> errorMessage = res.message
                            }
                        }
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

@Composable
private fun RevolutListenerSection(revolutReader: RevolutReaderController) {
    val readerEnabled by revolutReader.readerEnabled.collectAsStateWithLifecycle()
    var hasSystemAccess by remember { mutableStateOf(revolutReader.hasSystemAccess()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, revolutReader) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasSystemAccess = revolutReader.hasSystemAccess()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Abschnitt(stringResource(R.string.revolut_settings_section))
    Listengruppe {
        zeile {
            ListenZeile(
                title = stringResource(R.string.revolut_access_title),
                supporting = stringResource(
                    if (hasSystemAccess) R.string.revolut_access_on else R.string.revolut_access_off,
                ),
                leading = {
                    IconScheibe(
                        NotificationsIcon,
                        if (hasSystemAccess) Tone.Free else Tone.Attention,
                    )
                },
                innen = GruppenZeileInnen,
                onClick = revolutReader::openSystemListenerSettings,
                onClickLabel = stringResource(R.string.revolut_access_action),
            )
        }
        zeile {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = readerEnabled,
                        role = Role.Switch,
                        onValueChange = revolutReader::setReaderEnabled,
                    )
                    .padding(GruppenZeileInnen),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.revolut_toggle_title), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.revolut_toggle_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = readerEnabled, onCheckedChange = null)
            }
        }
    }
    Kachel(modifier = Modifier.fillMaxWidth(), tone = Tone.Neutral, betont = false) {
        Text(
            stringResource(R.string.revolut_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
