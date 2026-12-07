package app.kiumu.accura.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kiumu.accura.R
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.FinanceRepository
import app.kiumu.accura.data.kern.BackupCrypto
import app.kiumu.accura.data.kern.BackupCryptoException
import app.kiumu.accura.reminder.AndroidDataAgeReminderController
import app.kiumu.accura.reminder.DataAgeReminderController
import app.kiumu.accura.revolut.RevolutReaderController
import app.kiumu.accura.security.AppLockController
import app.kiumu.accura.security.AppLockTimeout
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
import app.kiumu.accura.ui.katalog.LockIcon
import app.kiumu.accura.ui.katalog.NotificationsIcon
import app.kiumu.accura.ui.katalog.SettingsIcon
import app.kiumu.accura.ui.katalog.ShieldIcon
import app.kiumu.accura.ui.katalog.Tone
import app.kiumu.accura.ui.katalog.VisibilityIcon
import app.kiumu.accura.ui.katalog.VisibilityOffIcon
import app.kiumu.accura.ui.theme.Raster
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.Arrays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Einstellungen, App-Schutz (Biometrie/PIN), Erinnerungen, verschlüsselte und unverschlüsselte
 * lokale Datensicherung (Storage Access Framework) sowie Revolut-Mitleser.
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
    appLock: AppLockController? = null,
    dataAgeReminder: DataAgeReminderController? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingPlainImportJson by remember { mutableStateOf<String?>(null) }
    var pendingEncryptedImportJson by remember { mutableStateOf<String?>(null) }
    var showEncryptExportDialog by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf<CharArray?>(null) }
    var confirmPlainExport by remember { mutableStateOf(false) }
    var confirmLoadSample by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val encryptedExportSuccess = stringResource(R.string.settings_export_encrypted_success)
    val exportSuccess = stringResource(R.string.settings_export_success)
    val importSuccess = stringResource(R.string.settings_import_success)
    val sampleLoaded = stringResource(R.string.settings_sample_loaded)
    val clearedText = stringResource(R.string.settings_cleared)
    val exportFailed = stringResource(R.string.error_export_failed)
    val exportOpenFailed = stringResource(R.string.error_export_open_failed)
    val importReadFailed = stringResource(R.string.error_import_read_failed)
    val importFailed = stringResource(R.string.error_import_failed)

    val clearPendingExportPassword: () -> Unit = {
        pendingExportPassword?.let { Arrays.fill(it, '\u0000') }
        pendingExportPassword = null
    }

    val encryptedExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val passwordChars = pendingExportPassword
        pendingExportPassword = null
        if (uri == null || passwordChars == null) {
            passwordChars?.let { Arrays.fill(it, '\u0000') }
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            try {
                when (val res = repository.exportJson()) {
                    is EditResult.Failure -> errorMessage = res.message ?: exportFailed
                    is EditResult.Success -> {
                        val encryptedResult = withContext(Dispatchers.Default) {
                            BackupCrypto.encrypt(res.value, passwordChars)
                        }
                        encryptedResult.fold(
                            onSuccess = { containerJson ->
                                val writeResult = withContext(Dispatchers.IO) {
                                    runCatching {
                                        context.contentResolver.openOutputStream(uri)?.use { out ->
                                            out.write(containerJson.toByteArray(StandardCharsets.UTF_8))
                                        } ?: error(exportOpenFailed)
                                    }
                                }
                                writeResult.fold(
                                    onSuccess = {
                                        errorMessage = null
                                        onShowMessage(encryptedExportSuccess)
                                    },
                                    onFailure = { errorMessage = exportFailed },
                                )
                            },
                            onFailure = { errorMessage = exportFailed },
                        )
                    }
                }
            } finally {
                Arrays.fill(passwordChars, '\u0000')
            }
        }
    }

    val plainExportLauncher = rememberLauncherForActivityResult(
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
                onSuccess = { raw ->
                    errorMessage = null
                    if (BackupCrypto.isEncryptedBackup(raw)) {
                        pendingEncryptedImportJson = raw
                    } else {
                        pendingPlainImportJson = raw
                    }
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
            Text(stringResource(R.string.settings_local_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.settings_local_text), style = MaterialTheme.typography.bodyMedium)
        }

        if (appLock != null) {
            AppLockSection(appLock = appLock)
        }

        if (dataAgeReminder != null) {
            DataAgeReminderSection(
                reminderController = dataAgeReminder,
                onShowMessage = onShowMessage,
            )
        }

        Abschnitt(stringResource(R.string.settings_backup_section))
        Listengruppe {
            zeile {
                ListenZeile(
                    title = stringResource(R.string.settings_export_encrypted_title),
                    supporting = stringResource(R.string.settings_export_encrypted_text),
                    leading = { IconScheibe(LockIcon, Tone.Free) },
                    innen = GruppenZeileInnen,
                    onClick = { showEncryptExportDialog = true },
                    onClickLabel = stringResource(R.string.settings_export_encrypted_title),
                )
            }
            zeile {
                ListenZeile(
                    title = stringResource(R.string.settings_import_title),
                    supporting = stringResource(R.string.settings_import_text),
                    leading = { IconScheibe(ImportIcon, Tone.Reserve) },
                    innen = GruppenZeileInnen,
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    onClickLabel = stringResource(R.string.settings_import_title),
                )
            }
            zeile {
                ListenZeile(
                    title = stringResource(R.string.settings_export_title),
                    supporting = stringResource(R.string.settings_export_text),
                    leading = { IconScheibe(ExportIcon, Tone.Attention) },
                    innen = GruppenZeileInnen,
                    onClick = { confirmPlainExport = true },
                    onClickLabel = stringResource(R.string.settings_export_title),
                )
            }
        }

        if (revolutReader != null) {
            RevolutListenerSection(revolutReader)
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

    if (showEncryptExportDialog) {
        BackupEncryptPasswordDialog(
            onDismiss = {
                showEncryptExportDialog = false
                clearPendingExportPassword()
            },
            onConfirm = { passwordChars ->
                showEncryptExportDialog = false
                clearPendingExportPassword()
                pendingExportPassword = passwordChars
                encryptedExportLauncher.launch("accura-sicherung-$today.enc.json")
            },
        )
    }

    if (confirmPlainExport) {
        AlertDialog(
            onDismissRequest = { confirmPlainExport = false },
            title = { Text(stringResource(R.string.settings_export_plain_warn_title)) },
            text = { Text(stringResource(R.string.settings_export_plain_warn_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmPlainExport = false
                        plainExportLauncher.launch("accura-sicherung-$today.json")
                    },
                ) { Text(stringResource(R.string.settings_export_plain_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmPlainExport = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val encryptedPayload = pendingEncryptedImportJson
    if (encryptedPayload != null) {
        BackupDecryptImportDialog(
            encryptedPayload = encryptedPayload,
            repository = repository,
            onDismiss = { pendingEncryptedImportJson = null },
            onImported = {
                pendingEncryptedImportJson = null
                errorMessage = null
                onShowMessage(importSuccess)
            },
        )
    }

    val importPayload = pendingPlainImportJson
    if (importPayload != null) {
        AlertDialog(
            onDismissRequest = { pendingPlainImportJson = null },
            title = { Text(stringResource(R.string.settings_import_confirm_title)) },
            text = { Text(stringResource(R.string.settings_import_confirm_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingPlainImportJson = null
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
                TextButton(onClick = { pendingPlainImportJson = null }) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppLockSection(appLock: AppLockController) {
    val lockState by appLock.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, appLock) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                appLock.refreshAvailability()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Abschnitt(stringResource(R.string.settings_security_section))
    Listengruppe {
        zeile {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = lockState.enabled,
                        enabled = lockState.deviceAuthAvailable,
                        role = Role.Switch,
                        onValueChange = appLock::setEnabled,
                    )
                    .padding(GruppenZeileInnen),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconScheibe(
                    ShieldIcon,
                    when {
                        !lockState.deviceAuthAvailable -> Tone.Attention
                        lockState.enabled -> Tone.Free
                        else -> Tone.Neutral
                    },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_lock_toggle_title), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = stringResource(
                            when {
                                !lockState.deviceAuthAvailable -> R.string.settings_lock_unavailable
                                lockState.enabled -> R.string.settings_lock_toggle_on
                                else -> R.string.settings_lock_toggle_off
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = lockState.enabled,
                    enabled = lockState.deviceAuthAvailable,
                    onCheckedChange = null,
                )
            }
        }
        if (lockState.enabled) {
            zeile {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(GruppenZeileInnen),
                    verticalArrangement = Arrangement.spacedBy(Raster.Eng),
                ) {
                    Text(
                        stringResource(R.string.settings_lock_timeout_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AppLockTimeout.entries.forEach { timeout ->
                            FilterChip(
                                selected = lockState.timeout == timeout,
                                onClick = { appLock.setTimeout(timeout) },
                                label = { Text(stringResource(timeout.labelRes())) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun AppLockTimeout.labelRes(): Int = when (this) {
    AppLockTimeout.IMMEDIATE -> R.string.settings_lock_timeout_immediate
    AppLockTimeout.ONE_MINUTE -> R.string.settings_lock_timeout_1m
    AppLockTimeout.FIVE_MINUTES -> R.string.settings_lock_timeout_5m
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DataAgeReminderSection(
    reminderController: DataAgeReminderController,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val reminderState by reminderController.state.collectAsStateWithLifecycle()
    val deniedText = stringResource(R.string.settings_reminder_permission_denied)

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            reminderController.setEnabled(true)
        } else {
            reminderController.setEnabled(false)
            onShowMessage(deniedText)
        }
    }

    val onToggleReminder: (Boolean) -> Unit = { enable ->
        if (!enable) {
            reminderController.setEnabled(false)
        } else if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !AndroidDataAgeReminderController.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            reminderController.setEnabled(true)
        }
    }

    Abschnitt(stringResource(R.string.settings_reminder_section))
    Listengruppe {
        zeile {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = reminderState.enabled,
                        role = Role.Switch,
                        onValueChange = onToggleReminder,
                    )
                    .padding(GruppenZeileInnen),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconScheibe(NotificationsIcon, if (reminderState.enabled) Tone.Free else Tone.Neutral)
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_reminder_toggle_title), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.settings_reminder_toggle_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = reminderState.enabled, onCheckedChange = null)
            }
        }
        if (reminderState.enabled) {
            zeile {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(GruppenZeileInnen),
                    verticalArrangement = Arrangement.spacedBy(Raster.Eng),
                ) {
                    Text(
                        stringResource(R.string.settings_reminder_threshold_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = reminderState.thresholdDays == 7,
                            onClick = { reminderController.setThresholdDays(7) },
                            label = { Text(stringResource(R.string.settings_reminder_days_7)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        FilterChip(
                            selected = reminderState.thresholdDays == 14,
                            onClick = { reminderController.setThresholdDays(14) },
                            label = { Text(stringResource(R.string.settings_reminder_days_14)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        }
    }
    Kachel(modifier = Modifier.fillMaxWidth(), tone = Tone.Neutral, betont = false) {
        Text(
            stringResource(R.string.settings_reminder_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BackupEncryptPasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (CharArray) -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val tooShort = password.isNotEmpty() && password.length < BackupCrypto.MIN_PASSWORD_LENGTH
    val mismatch = confirmPassword.isNotEmpty() && password != confirmPassword
    val valid = password.length >= BackupCrypto.MIN_PASSWORD_LENGTH &&
        !password.all { it.isWhitespace() } &&
        password == confirmPassword

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_encrypt_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng)) {
                Text(
                    stringResource(R.string.backup_encrypt_dialog_text),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    singleLine = true,
                    isError = tooShort,
                    supportingText = if (tooShort) {
                        { Text(stringResource(R.string.backup_password_too_short)) }
                    } else {
                        null
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) VisibilityOffIcon else VisibilityIcon,
                                contentDescription = stringResource(
                                    if (showPassword) R.string.backup_password_hide else R.string.backup_password_show,
                                ),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text(stringResource(R.string.backup_password_confirm_label)) },
                    singleLine = true,
                    isError = mismatch,
                    supportingText = if (mismatch) {
                        { Text(stringResource(R.string.backup_password_mismatch)) }
                    } else {
                        null
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onConfirm(password.toCharArray()) },
            ) { Text(stringResource(R.string.backup_encrypt_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun BackupDecryptImportDialog(
    encryptedPayload: String,
    repository: FinanceRepository,
    onDismiss: () -> Unit,
    onImported: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val wrongPasswordMsg = stringResource(R.string.backup_decrypt_wrong_password)
    val invalidContainerMsg = stringResource(R.string.backup_decrypt_invalid_container)
    val importFailedMsg = stringResource(R.string.error_import_failed)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.backup_decrypt_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng)) {
                Text(
                    stringResource(R.string.backup_decrypt_dialog_text),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorText = null
                    },
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    singleLine = true,
                    enabled = !busy,
                    isError = errorText != null,
                    supportingText = errorText?.let { msg -> { Text(msg) } },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) VisibilityOffIcon else VisibilityIcon,
                                contentDescription = stringResource(
                                    if (showPassword) R.string.backup_password_hide else R.string.backup_password_show,
                                ),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && password.isNotEmpty(),
                onClick = {
                    busy = true
                    errorText = null
                    val pwdChars = password.toCharArray()
                    scope.launch {
                        try {
                            val decrypted = withContext(Dispatchers.Default) {
                                BackupCrypto.decrypt(encryptedPayload, pwdChars)
                            }
                            decrypted.fold(
                                onSuccess = { plainJson ->
                                    when (val res = repository.importJson(plainJson)) {
                                        is EditResult.Success -> {
                                            busy = false
                                            onImported()
                                        }
                                        is EditResult.Failure -> {
                                            busy = false
                                            errorText = res.message ?: importFailedMsg
                                        }
                                    }
                                },
                                onFailure = { ex ->
                                    busy = false
                                    errorText = when (ex) {
                                        is BackupCryptoException.AuthenticationFailed,
                                        is BackupCryptoException.EmptyPassword,
                                        -> wrongPasswordMsg
                                        is BackupCryptoException.InvalidContainer -> invalidContainerMsg
                                        else -> wrongPasswordMsg
                                    }
                                },
                            )
                        } finally {
                            Arrays.fill(pwdChars, '\u0000')
                        }
                    }
                },
            ) { Text(stringResource(R.string.backup_decrypt_confirm)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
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
                Column(modifier = Modifier.weight(1f)) {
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
