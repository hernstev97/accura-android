package app.kiumu.accura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kiumu.accura.R
import app.kiumu.accura.data.CsvImportItem
import app.kiumu.accura.data.CsvImportRequest
import app.kiumu.accura.data.CsvImportSummary
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.FinanceRepository
import app.kiumu.accura.data.kern.CsvBankFormat
import app.kiumu.accura.data.kern.CsvDuplicateReason
import app.kiumu.accura.data.kern.CsvImportCandidate
import app.kiumu.accura.data.kern.CsvParseResult
import app.kiumu.accura.data.model.EditableAccount
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionStatus
import app.kiumu.accura.ui.format.formatCents
import app.kiumu.accura.ui.format.formatDay
import app.kiumu.accura.ui.format.formatSignedCents
import app.kiumu.accura.ui.katalog.AuswahlEinzeln
import app.kiumu.accura.ui.katalog.BetragGross
import app.kiumu.accura.ui.katalog.Blatt
import app.kiumu.accura.ui.katalog.HinweisKarte
import app.kiumu.accura.ui.katalog.Kachel
import app.kiumu.accura.ui.katalog.Marke
import app.kiumu.accura.ui.katalog.StackedFontScale
import app.kiumu.accura.ui.katalog.Tone
import app.kiumu.accura.ui.theme.Raster
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * Vorschau- und Bestätigungsblatt für den CSV-Import (Revolut & DKB): zeigt erkanntes Format,
 * neue Buchungen, erkannte Duplikate, übersprungene Zeilen sowie Kategorie-Auswahl und
 * Einzel-An-/Abwahl vor dem atomaren Speichern in Room.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CsvImportSheet(
    parseResult: CsvParseResult,
    accounts: List<EditableAccount>,
    today: LocalDate,
    repository: FinanceRepository,
    onDismiss: () -> Unit,
    onImported: (CsvImportSummary) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val categories = standardSpendingCategories()
    val activeAccounts = remember(accounts) { accounts.filter { it.active } }

    var importAsDraft by rememberSaveable { mutableStateOf(false) }
    var saveMerchantRules by rememberSaveable { mutableStateOf(false) }
    var selectedAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedRowIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val selectedMap = remember(parseResult) {
        mutableStateMapOf<Int, Boolean>().apply {
            parseResult.candidates.forEach { candidate ->
                this[candidate.rowIndex] = !candidate.isDuplicate
            }
        }
    }
    val categoryMap = remember(parseResult) {
        mutableStateMapOf<Int, String>().apply {
            parseResult.candidates.forEach { candidate ->
                this[candidate.rowIndex] = candidate.suggestedCategory
            }
        }
    }

    val selectedCandidates = parseResult.candidates.filter { selectedMap[it.rowIndex] == true }
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    val saveErrorFallback = stringResource(R.string.error_save_failed)

    Blatt(
        titel = stringResource(R.string.csv_import_sheet_title),
        onDismiss = { if (!busy) onDismiss() },
    ) {
        if (errorMessage != null) {
            HinweisKarte(title = stringResource(R.string.error_title), text = errorMessage.orEmpty())
        }

        // Zusammenfassung: erkanntes Bankformat, neue Buchungen, Duplikate & übersprungene Zeilen
        Kachel(modifier = Modifier.fillMaxWidth(), tone = Tone.Reserve, betont = false) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Marke(stringResource(parseResult.format.labelRes()))
                Marke(
                    if (parseResult.duplicateCount > 0) {
                        stringResource(
                            R.string.csv_summary_new_and_dups,
                            parseResult.newCount,
                            pluralStringResource(R.plurals.csv_duplicates_skipped, parseResult.duplicateCount, parseResult.duplicateCount),
                        )
                    } else {
                        stringResource(R.string.csv_summary_new_only, parseResult.newCount)
                    },
                )
            }
            if (parseResult.skippedStatusCount > 0) {
                Text(
                    pluralStringResource(R.plurals.csv_skipped_status, parseResult.skippedStatusCount, parseResult.skippedStatusCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (parseResult.skippedNonEurCount > 0) {
                Text(
                    pluralStringResource(R.plurals.csv_skipped_non_eur, parseResult.skippedNonEurCount, parseResult.skippedNonEurCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (parseResult.candidates.isEmpty()) {
                Text(
                    stringResource(R.string.csv_summary_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        if (parseResult.candidates.isNotEmpty()) {
            AuswahlEinzeln(
                label = stringResource(R.string.csv_status_label),
                optionen = listOf(
                    stringResource(R.string.csv_status_confirmed),
                    stringResource(R.string.csv_status_draft),
                ),
                gewaehlt = if (importAsDraft) 1 else 0,
                onWahl = { idx -> importAsDraft = (idx == 1) },
            )

            if (activeAccounts.isNotEmpty()) {
                Text(stringResource(R.string.spending_field_account), style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = selectedAccountId == null,
                        onClick = { selectedAccountId = null },
                        label = { Text(stringResource(R.string.spending_account_none)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    activeAccounts.forEach { acc ->
                        FilterChip(
                            selected = selectedAccountId == acc.id,
                            onClick = { selectedAccountId = acc.id },
                            label = { Text(acc.name) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = saveMerchantRules,
                        role = Role.Checkbox,
                        onValueChange = { saveMerchantRules = it },
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(checked = saveMerchantRules, onCheckedChange = null)
                Text(stringResource(R.string.csv_save_rules_label), style = MaterialTheme.typography.bodyMedium)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = {
                        parseResult.candidates.forEach { c -> selectedMap[c.rowIndex] = !c.isDuplicate }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.csv_select_all_new)) }
                TextButton(
                    onClick = {
                        parseResult.candidates.forEach { c -> selectedMap[c.rowIndex] = false }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.csv_select_none)) }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng)) {
                parseResult.candidates.forEach { candidate ->
                    val checked = selectedMap[candidate.rowIndex] == true
                    val currentCategory = categoryMap[candidate.rowIndex] ?: candidate.suggestedCategory
                    val expanded = expandedRowIndex == candidate.rowIndex
                    CsvCandidateRow(
                        candidate = candidate,
                        today = today,
                        checked = checked,
                        category = currentCategory,
                        expanded = expanded,
                        categories = categories,
                        stacked = stacked,
                        onToggleChecked = { selectedMap[candidate.rowIndex] = it },
                        onToggleExpandCategory = {
                            expandedRowIndex = if (expanded) null else candidate.rowIndex
                        },
                        onSelectCategory = { newCat ->
                            categoryMap[candidate.rowIndex] = newCat
                            expandedRowIndex = null
                        },
                    )
                }
            }
        }

        val onConfirmImport: () -> Unit = {
            if (selectedCandidates.isNotEmpty() && !busy) {
                busy = true
                errorMessage = null
                val targetStatus = if (importAsDraft) TransactionStatus.DRAFT else TransactionStatus.CONFIRMED
                val items = selectedCandidates.map { c ->
                    CsvImportItem(
                        amountCents = c.amountCents,
                        direction = c.direction,
                        merchant = c.merchant,
                        category = categoryMap[c.rowIndex] ?: c.suggestedCategory,
                        day = c.day,
                        timestampMillis = c.timestampMillis,
                        dedupeHash = c.dedupeHash,
                        accountId = selectedAccountId,
                        note = c.note,
                        status = targetStatus,
                    )
                }
                scope.launch {
                    val res = repository.importCsvTransactions(
                        CsvImportRequest(
                            items = items,
                            saveMerchantRules = saveMerchantRules,
                        ),
                    )
                    busy = false
                    when (res) {
                        is EditResult.Success -> onImported(res.value)
                        is EditResult.Failure -> errorMessage = res.message ?: saveErrorFallback
                    }
                }
            }
        }

        val importLabel = pluralStringResource(R.plurals.csv_import_confirm_button, selectedCandidates.size, selectedCandidates.size)
        val canImport = !busy && selectedCandidates.isNotEmpty()
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onConfirmImport,
                    enabled = canImport,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(importLabel) }
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.action_cancel)) }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Raster.Eng), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !busy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.action_cancel)) }
                Button(
                    onClick = onConfirmImport,
                    enabled = canImport,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(importLabel) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CsvCandidateRow(
    candidate: CsvImportCandidate,
    today: LocalDate,
    checked: Boolean,
    category: String,
    expanded: Boolean,
    categories: List<String>,
    stacked: Boolean,
    onToggleChecked: (Boolean) -> Unit,
    onToggleExpandCategory: () -> Unit,
    onSelectCategory: (String) -> Unit,
) {
    val isIncome = candidate.direction == TransactionDirection.INCOME
    val amountText = if (isIncome) formatSignedCents(candidate.amountCents) else formatCents(-candidate.amountCents)
    val tone = when {
        candidate.isDuplicate -> Tone.Attention
        isIncome -> Tone.Free
        else -> Tone.Neutral
    }

    Kachel(modifier = Modifier.fillMaxWidth(), tone = tone, betont = false) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = onToggleChecked),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(candidate.merchant, style = MaterialTheme.typography.titleSmall)
                Text(
                    formatDay(candidate.day, today),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (stacked) {
                    BetragGross(amountText, style = MaterialTheme.typography.titleMedium)
                }
            }
            if (!stacked) {
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilterChip(
                selected = expanded,
                onClick = onToggleExpandCategory,
                label = { Text(category) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            when (candidate.duplicateReason) {
                CsvDuplicateReason.EXACT_HASH -> Marke(stringResource(R.string.csv_duplicate_exact))
                CsvDuplicateReason.SOFT_MATCH -> Marke(stringResource(R.string.csv_duplicate_soft))
                null -> Unit
            }
        }

        if (expanded) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                categories.forEach { option ->
                    FilterChip(
                        selected = category.equals(option, ignoreCase = true),
                        onClick = { onSelectCategory(option) },
                        label = { Text(option) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
    }
}

private fun CsvBankFormat.labelRes(): Int = when (this) {
    CsvBankFormat.REVOLUT -> R.string.csv_format_revolut
    CsvBankFormat.DKB_GIRO -> R.string.csv_format_dkb_giro
    CsvBankFormat.DKB_CARD -> R.string.csv_format_dkb_card
    CsvBankFormat.UNKNOWN -> R.string.csv_import_sheet_title
}
