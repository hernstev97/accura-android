package app.kiumu.accura.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.kiumu.accura.R
import app.kiumu.accura.StevenZone
import app.kiumu.accura.data.AccountInputRequest
import app.kiumu.accura.data.BudgetItemInputRequest
import app.kiumu.accura.data.DebtInputRequest
import app.kiumu.accura.data.DebtStandEntry
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.FinanceRepository
import app.kiumu.accura.data.HouseholdMemberInputRequest
import app.kiumu.accura.data.PocketInputRequest
import app.kiumu.accura.data.RecordStandsRequest
import app.kiumu.accura.data.AccountStandEntry
import app.kiumu.accura.data.UpdateSettingsRequest
import app.kiumu.accura.data.kern.CalendarKern
import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.DebtKind
import app.kiumu.accura.data.model.EditableAccount
import app.kiumu.accura.data.model.EditableBudgetItem
import app.kiumu.accura.data.model.EditableDebt
import app.kiumu.accura.data.model.EditableHouseholdMember
import app.kiumu.accura.data.model.EditablePocket
import app.kiumu.accura.data.model.EditableSettings
import app.kiumu.accura.data.model.Necessity
import app.kiumu.accura.ui.format.BetragEingabe
import app.kiumu.accura.ui.format.parseBetrag
import app.kiumu.accura.ui.katalog.AuswahlEinzeln
import app.kiumu.accura.ui.katalog.Betragsfeld
import app.kiumu.accura.ui.katalog.Blatt
import app.kiumu.accura.ui.katalog.HinweisKarte
import app.kiumu.accura.ui.katalog.aufklappen
import app.kiumu.accura.ui.katalog.zuklappen
import app.kiumu.accura.ui.theme.Raster
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Wandelt Cent-Beträge für das Betragsfeld in editierbaren deutschen Text (`1482,60` oder `1000`). */
fun centsToInputText(cents: Long): String {
    val abs = kotlin.math.abs(cents)
    val whole = abs / 100
    val frac = abs % 100
    return if (frac == 0L) whole.toString() else "$whole,${frac.toString().padStart(2, '0')}"
}

/** Wandelt Basispunkte in Prozenttext für Eingabefelder (`512` -> `5,12`). */
fun bpsToInputText(bps: Int): String {
    val whole = bps / 100
    val frac = bps % 100
    return if (frac == 0) whole.toString() else "$whole,${frac.toString().padStart(2, '0')}"
}

/** Liest Prozentangaben wie `5`, `5,1` oder `5,12` exakt als Basispunkte, ohne Kommazahlen. */
fun parsePercentToBps(raw: String): Int? {
    val t = raw.trim().replace("%", "").replace(" ", "").replace('.', ',')
    if (t.isEmpty()) return null
    val parts = t.split(',')
    if (parts.size > 2) return null
    val wholeStr = parts[0].ifEmpty { "0" }
    val fracStr = if (parts.size == 2) parts[1] else ""
    if (!wholeStr.all { it.isDigit() } || !fracStr.all { it.isDigit() } || fracStr.length > 2) return null
    val whole = wholeStr.toIntOrNull() ?: return null
    val frac = fracStr.padEnd(2, '0').toIntOrNull() ?: return null
    val bps = whole * 100 + frac
    return if (bps in 0..10_000) bps else null
}

fun Necessity.labelResource(): Int = when (this) {
    Necessity.ESSENTIAL -> R.string.necessity_essential
    Necessity.NECESSARY -> R.string.necessity_necessary
    Necessity.WORTHWHILE -> R.string.necessity_worthwhile
    Necessity.OPTIONAL -> R.string.necessity_optional
    Necessity.UNNECESSARY -> R.string.necessity_unnecessary
}

@Composable
private fun SheetError(error: String?) {
    if (error != null) {
        HinweisKarte(title = stringResource(R.string.error_title), text = error)
    }
}

@Composable
private fun SheetButtons(
    busy: Boolean,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    isActive: Boolean? = null,
    onToggleActive: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng), modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(Raster.Eng), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onCancel,
                enabled = !busy,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_cancel)) }
            Button(
                onClick = onSave,
                enabled = !busy && saveEnabled,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_save)) }
        }
        if (isActive != null && onToggleActive != null) {
            TextButton(
                onClick = onToggleActive,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(if (isActive) R.string.action_archive else R.string.action_restore))
            }
        }
    }
}

@Composable
fun SettingsEditSheet(
    current: EditableSettings?,
    repository: FinanceRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = onDismiss,
) {
    val scope = rememberCoroutineScope()
    var incomeText by rememberSaveable { mutableStateOf(current?.monthlyIncomeCents?.let(::centsToInputText).orEmpty()) }
    var salaryDayText by rememberSaveable { mutableStateOf(current?.salaryDay?.toString().orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedIncome = parseBetrag(incomeText)
    val parsedSalary = salaryDayText.trim().let { if (it.isEmpty()) null else it.toIntOrNull() }
    val salaryValid = salaryDayText.trim().isEmpty() || (parsedSalary != null && parsedSalary in 1..31)
    val incomeValid = parsedIncome is BetragEingabe.Leer || (parsedIncome is BetragEingabe.Gueltig && parsedIncome.cents >= 0L)
    val saveErrorText = stringResource(R.string.error_save_failed)

    Blatt(titel = stringResource(R.string.manage_income_title), onDismiss = onDismiss) {
        SheetError(error)
        Betragsfeld(
            label = stringResource(R.string.field_income_monthly),
            text = incomeText,
            onTextChange = { incomeText = it; error = null },
        )
        OutlinedTextField(
            value = salaryDayText,
            onValueChange = { salaryDayText = it; error = null },
            label = { Text(stringResource(R.string.field_salary_day)) },
            singleLine = true,
            isError = !salaryValid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        SheetButtons(
            busy = busy,
            saveEnabled = incomeValid && salaryValid,
            onCancel = onDismiss,
            onSave = {
                busy = true
                scope.launch {
                    val cents = (parsedIncome as? BetragEingabe.Gueltig)?.cents
                    val res = repository.updateSettings(
                        UpdateSettingsRequest(
                            monthlyIncomeCents = cents,
                            salaryDay = parsedSalary,
                            homeTimeZone = current?.homeTimeZone ?: StevenZone.id,
                            expected = current,
                        ),
                    )
                    busy = false
                    when (res) {
                        is EditResult.Success -> onSaved()
                        is EditResult.Failure -> error = res.message ?: saveErrorText
                    }
                }
            },
        )
    }
}

@Composable
fun AccountEditSheet(
    existing: EditableAccount?,
    today: LocalDate,
    repository: FinanceRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = onDismiss,
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: AccountKind.BANK) }
    var standText by rememberSaveable { mutableStateOf(existing?.stand?.let { centsToInputText(it.balanceCents) }.orEmpty()) }
    var standMinus by rememberSaveable { mutableStateOf((existing?.stand?.balanceCents ?: 0L) < 0L) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedStand = parseBetrag(standText, standMinus)
    val standValid = parsedStand !is BetragEingabe.Ungueltig
    val archiveErrorText = stringResource(R.string.error_archive_failed)
    val saveErrorText = stringResource(R.string.error_save_failed)
    val standErrorText = stringResource(R.string.error_stand_save_failed)
    val kindLabels = listOf(
        stringResource(R.string.account_kind_bank),
        stringResource(R.string.account_kind_wallet),
        stringResource(R.string.account_kind_cash),
    )

    Blatt(
        titel = existing?.name ?: stringResource(R.string.manage_add_account),
        onDismiss = onDismiss,
    ) {
        SheetError(error)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; error = null },
            label = { Text(stringResource(R.string.field_account_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        AuswahlEinzeln(
            label = stringResource(R.string.field_account_kind),
            optionen = kindLabels,
            gewaehlt = AccountKind.entries.indexOf(kind),
            onWahl = { kind = AccountKind.entries[it] },
        )
        Betragsfeld(
            label = stringResource(R.string.field_account_stand),
            text = standText,
            onTextChange = { standText = it; error = null },
            minus = standMinus,
            onMinusChange = { standMinus = it; error = null },
        )
        SheetButtons(
            busy = busy,
            saveEnabled = name.isNotBlank() && standValid,
            onCancel = onDismiss,
            isActive = existing?.active,
            onToggleActive = existing?.let { acc ->
                {
                    busy = true
                    scope.launch {
                        val res = repository.setAccountActive(acc.id, !acc.active, acc)
                        busy = false
                        when (res) {
                            is EditResult.Success -> onSaved()
                            is EditResult.Failure -> error = res.message ?: archiveErrorText
                        }
                    }
                }
            },
            onSave = {
                busy = true
                scope.launch {
                    val res = repository.saveAccount(
                        AccountInputRequest(
                            id = existing?.id,
                            name = name,
                            kind = kind,
                            order = existing?.order,
                            expected = existing,
                        ),
                    )
                    when (res) {
                        is EditResult.Failure -> {
                            busy = false
                            error = res.message ?: saveErrorText
                        }
                        is EditResult.Success -> {
                            val newStand = (parsedStand as? BetragEingabe.Gueltig)?.cents
                            val shouldRecordStand = newStand != null &&
                                (existing == null || newStand != existing.stand?.balanceCents)
                            if (shouldRecordStand) {
                                val standRes = repository.recordStands(
                                    RecordStandsRequest(
                                        day = today,
                                        accounts = listOf(
                                            AccountStandEntry(
                                                id = res.value,
                                                balanceCents = newStand,
                                                expected = existing?.stand,
                                            ),
                                        ),
                                    ),
                                )
                                busy = false
                                when (standRes) {
                                    is EditResult.Success -> onSaved()
                                    is EditResult.Failure -> error = standRes.message ?: standErrorText
                                }
                            } else {
                                busy = false
                                onSaved()
                            }
                        }
                    }
                }
            },
        )
    }
}

@Composable
fun PocketEditSheet(
    existing: EditablePocket?,
    activeAccounts: List<EditableAccount>,
    today: LocalDate,
    repository: FinanceRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = onDismiss,
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var accountId by rememberSaveable { mutableStateOf(existing?.accountId ?: activeAccounts.firstOrNull()?.id.orEmpty()) }
    var standText by rememberSaveable { mutableStateOf(existing?.stand?.let { centsToInputText(it.balanceCents) }.orEmpty()) }
    var standMinus by rememberSaveable { mutableStateOf((existing?.stand?.balanceCents ?: 0L) < 0L) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedStand = parseBetrag(standText, standMinus)
    val standValid = parsedStand !is BetragEingabe.Ungueltig
    val archiveErrorText = stringResource(R.string.error_archive_failed)
    val saveErrorText = stringResource(R.string.error_save_failed)
    val standErrorText = stringResource(R.string.error_stand_save_failed)

    Blatt(
        titel = existing?.name ?: stringResource(R.string.manage_add_pocket),
        onDismiss = onDismiss,
    ) {
        SheetError(error)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; error = null },
            label = { Text(stringResource(R.string.field_pocket_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (activeAccounts.isNotEmpty()) {
            AuswahlEinzeln(
                label = stringResource(R.string.field_pocket_account),
                optionen = activeAccounts.map { it.name },
                gewaehlt = activeAccounts.indexOfFirst { it.id == accountId }.takeIf { it >= 0 },
                onWahl = { accountId = activeAccounts[it].id },
            )
        }
        Betragsfeld(
            label = stringResource(R.string.field_pocket_stand),
            text = standText,
            onTextChange = { standText = it; error = null },
            minus = standMinus,
            onMinusChange = { standMinus = it; error = null },
        )
        SheetButtons(
            busy = busy,
            saveEnabled = name.isNotBlank() && accountId.isNotBlank() && standValid,
            onCancel = onDismiss,
            isActive = existing?.active,
            onToggleActive = existing?.let { pocket ->
                {
                    busy = true
                    scope.launch {
                        val res = repository.setPocketActive(pocket.id, !pocket.active, pocket)
                        busy = false
                        when (res) {
                            is EditResult.Success -> onSaved()
                            is EditResult.Failure -> error = res.message ?: archiveErrorText
                        }
                    }
                }
            },
            onSave = {
                busy = true
                scope.launch {
                    val res = repository.savePocket(
                        PocketInputRequest(
                            id = existing?.id,
                            accountId = accountId,
                            name = name,
                            order = existing?.order,
                            expected = existing,
                        ),
                    )
                    when (res) {
                        is EditResult.Failure -> {
                            busy = false
                            error = res.message ?: saveErrorText
                        }
                        is EditResult.Success -> {
                            val newStand = (parsedStand as? BetragEingabe.Gueltig)?.cents
                            val shouldRecordStand = newStand != null &&
                                (existing == null || newStand != existing.stand?.balanceCents)
                            if (shouldRecordStand) {
                                val standRes = repository.recordStands(
                                    RecordStandsRequest(
                                        day = today,
                                        pockets = listOf(
                                            AccountStandEntry(
                                                id = res.value,
                                                balanceCents = newStand,
                                                expected = existing?.stand,
                                            ),
                                        ),
                                    ),
                                )
                                busy = false
                                when (standRes) {
                                    is EditResult.Success -> onSaved()
                                    is EditResult.Failure -> error = standRes.message ?: standErrorText
                                }
                            } else {
                                busy = false
                                onSaved()
                            }
                        }
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetItemEditSheet(
    existing: EditableBudgetItem?,
    repository: FinanceRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = onDismiss,
) {
    val scope = rememberCoroutineScope()
    val defaultCategory = stringResource(R.string.category_housing)
    val categorySuggestions = listOf(
        defaultCategory,
        stringResource(R.string.category_groceries),
        stringResource(R.string.category_insurance),
        stringResource(R.string.category_mobility),
        stringResource(R.string.category_subscription),
        stringResource(R.string.category_contract),
        stringResource(R.string.category_leisure),
        stringResource(R.string.category_reserve),
    )
    var label by rememberSaveable { mutableStateOf(existing?.label.orEmpty()) }
    var amountText by rememberSaveable { mutableStateOf(existing?.let { centsToInputText(it.monthlyAmountCents) }.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: BudgetKind.EXPENSE) }
    var necessity by rememberSaveable { mutableStateOf(existing?.necessity ?: Necessity.NECESSARY) }
    var category by rememberSaveable { mutableStateOf(existing?.category ?: defaultCategory) }
    var dueDayText by rememberSaveable { mutableStateOf(existing?.dueDay?.toString().orEmpty()) }
    var contractOpen by rememberSaveable {
        mutableStateOf(
            existing?.contractType != null ||
                existing?.contractEndDay != null ||
                existing?.noticePeriodDays != null ||
                existing?.noticePeriodMonths != null,
        )
    }
    var contractType by rememberSaveable { mutableStateOf(existing?.contractType.orEmpty()) }
    var contractEndDay by rememberSaveable { mutableStateOf(existing?.contractEndDay.orEmpty()) }
    var noticeUnit by rememberSaveable {
        mutableIntStateOf(
            when {
                existing?.noticePeriodDays != null -> 1
                existing?.noticePeriodMonths != null -> 2
                else -> 0
            },
        )
    }
    var noticeValue by rememberSaveable {
        mutableStateOf((existing?.noticePeriodDays ?: existing?.noticePeriodMonths)?.toString().orEmpty())
    }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedAmount = parseBetrag(amountText)
    val amountValid = parsedAmount is BetragEingabe.Gueltig && parsedAmount.cents >= 0L
    val parsedDueDay = dueDayText.trim().let { if (it.isEmpty()) null else it.toIntOrNull() }
    val dueDayValid = dueDayText.trim().isEmpty() || (parsedDueDay != null && parsedDueDay in 1..31)
    val endDayValid = contractEndDay.trim().isEmpty() || CalendarKern.parseStrictDay(contractEndDay) != null
    val parsedNoticeVal = noticeValue.trim().toIntOrNull()
    val noticeValid = noticeUnit == 0 || (parsedNoticeVal != null && parsedNoticeVal >= 0)

    Blatt(
        titel = existing?.label ?: stringResource(R.string.manage_add_budget),
        onDismiss = onDismiss,
    ) {
        SheetError(error)
        OutlinedTextField(
            value = label,
            onValueChange = { label = it; error = null },
            label = { Text(stringResource(R.string.field_budget_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Betragsfeld(
            label = stringResource(R.string.field_budget_amount),
            text = amountText,
            onTextChange = { amountText = it; error = null },
        )
        AuswahlEinzeln(
            label = stringResource(R.string.field_budget_kind),
            optionen = listOf(stringResource(R.string.budget_kind_expense), stringResource(R.string.budget_kind_reserve)),
            gewaehlt = BudgetKind.entries.indexOf(kind),
            onWahl = { kind = BudgetKind.entries[it] },
        )
        AuswahlEinzeln(
            label = stringResource(R.string.field_budget_necessity),
            optionen = Necessity.entries.map { stringResource(it.labelResource()) },
            gewaehlt = Necessity.entries.indexOf(necessity),
            onWahl = { necessity = Necessity.entries[it] },
        )
        OutlinedTextField(
            value = category,
            onValueChange = { category = it; error = null },
            label = { Text(stringResource(R.string.field_budget_category)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categorySuggestions.forEach { suggestion ->
                FilterChip(
                    selected = category.trim().equals(suggestion, ignoreCase = true),
                    onClick = { category = suggestion; error = null },
                    label = { Text(suggestion) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        OutlinedTextField(
            value = dueDayText,
            onValueChange = { dueDayText = it; error = null },
            label = { Text(stringResource(R.string.field_budget_due_day)) },
            singleLine = true,
            isError = !dueDayValid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        val contractStateText = stringResource(if (contractOpen) R.string.state_expanded else R.string.state_collapsed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { contractOpen = !contractOpen }
                .semantics { stateDescription = contractStateText },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.field_budget_contract_section), style = MaterialTheme.typography.titleSmall)
            Icon(if (contractOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
        }
        AnimatedVisibility(visible = contractOpen, enter = aufklappen(), exit = zuklappen()) {
            Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng)) {
                OutlinedTextField(
                    value = contractType,
                    onValueChange = { contractType = it; error = null },
                    label = { Text(stringResource(R.string.field_budget_contract_type)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = contractEndDay,
                    onValueChange = { contractEndDay = it; error = null },
                    label = { Text(stringResource(R.string.field_budget_contract_end)) },
                    singleLine = true,
                    isError = !endDayValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                AuswahlEinzeln(
                    label = stringResource(R.string.field_budget_notice_unit),
                    optionen = listOf(
                        stringResource(R.string.notice_unit_none),
                        stringResource(R.string.notice_unit_days),
                        stringResource(R.string.notice_unit_months),
                    ),
                    gewaehlt = noticeUnit,
                    onWahl = { noticeUnit = it; if (it == 0) noticeValue = "" },
                )
                if (noticeUnit != 0) {
                    val unitLabel = stringResource(if (noticeUnit == 1) R.string.notice_unit_days else R.string.notice_unit_months)
                    OutlinedTextField(
                        value = noticeValue,
                        onValueChange = { noticeValue = it; error = null },
                        label = { Text(stringResource(R.string.field_budget_notice_value, unitLabel)) },
                        singleLine = true,
                        isError = !noticeValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it; error = null },
            label = { Text(stringResource(R.string.field_note)) },
            modifier = Modifier.fillMaxWidth(),
        )
        val archiveErrorText = stringResource(R.string.error_archive_failed)
        val saveErrorText = stringResource(R.string.error_save_failed)
        SheetButtons(
            busy = busy,
            saveEnabled = label.isNotBlank() && category.isNotBlank() && amountValid && dueDayValid && endDayValid && noticeValid,
            onCancel = onDismiss,
            isActive = existing?.active,
            onToggleActive = existing?.let { item ->
                {
                    busy = true
                    scope.launch {
                        val res = repository.setBudgetItemActive(item.id, !item.active, item)
                        busy = false
                        when (res) {
                            is EditResult.Success -> onSaved()
                            is EditResult.Failure -> error = res.message ?: archiveErrorText
                        }
                    }
                }
            },
            onSave = {
                val cents = (parsedAmount as? BetragEingabe.Gueltig)?.cents ?: return@SheetButtons
                busy = true
                scope.launch {
                    val res = repository.saveBudgetItem(
                        BudgetItemInputRequest(
                            id = existing?.id,
                            label = label,
                            monthlyAmountCents = cents,
                            necessity = necessity,
                            kind = kind,
                            category = category,
                            dueDay = parsedDueDay,
                            contractType = contractType.takeIf { it.isNotBlank() },
                            contractEndDay = contractEndDay.takeIf { it.isNotBlank() },
                            noticePeriodDays = if (noticeUnit == 1) parsedNoticeVal else null,
                            noticePeriodMonths = if (noticeUnit == 2) parsedNoticeVal else null,
                            note = note.takeIf { it.isNotBlank() },
                            order = existing?.order,
                            expected = existing,
                        ),
                    )
                    busy = false
                    when (res) {
                        is EditResult.Success -> onSaved()
                        is EditResult.Failure -> error = res.message ?: saveErrorText
                    }
                }
            },
        )
    }
}

@Composable
fun DebtEditSheet(
    existing: EditableDebt?,
    today: LocalDate,
    repository: FinanceRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = onDismiss,
) {
    val scope = rememberCoroutineScope()
    var lender by rememberSaveable { mutableStateOf(existing?.lender.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: DebtKind.LOAN) }
    var principalText by rememberSaveable { mutableStateOf(existing?.let { centsToInputText(it.principalCents) }.orEmpty()) }
    var nominalText by rememberSaveable { mutableStateOf(existing?.let { bpsToInputText(it.nominalRateBps) } ?: "0") }
    var effectiveText by rememberSaveable { mutableStateOf(existing?.let { bpsToInputText(it.effectiveRateBps) } ?: "0") }
    var paymentText by rememberSaveable { mutableStateOf(existing?.let { centsToInputText(it.monthlyPaymentCents) }.orEmpty()) }
    var firstDayText by rememberSaveable { mutableStateOf(existing?.firstPaymentDay?.toString() ?: today.toString()) }
    var countText by rememberSaveable { mutableStateOf(existing?.paymentCount?.toString().orEmpty()) }
    var finalText by rememberSaveable { mutableStateOf(existing?.finalPaymentCents?.let(::centsToInputText).orEmpty()) }
    var specialText by rememberSaveable { mutableStateOf(existing?.specialRepaymentYearlyCents?.let(::centsToInputText).orEmpty()) }
    var bankStandText by rememberSaveable { mutableStateOf(existing?.stand?.let { centsToInputText(it.balanceCents) }.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedPrincipal = parseBetrag(principalText)
    val parsedPayment = parseBetrag(paymentText)
    val parsedNominal = parsePercentToBps(nominalText)
    val parsedEffective = parsePercentToBps(effectiveText)
    val parsedFirstDay = CalendarKern.parseStrictDay(firstDayText)
    val parsedCount = countText.trim().toIntOrNull()
    val parsedFinal = parseBetrag(finalText)
    val parsedSpecial = parseBetrag(specialText)
    val parsedBankStand = parseBetrag(bankStandText)

    val valid = lender.isNotBlank() &&
        parsedPrincipal is BetragEingabe.Gueltig && parsedPrincipal.cents >= 0L &&
        parsedPayment is BetragEingabe.Gueltig && parsedPayment.cents >= 0L &&
        parsedNominal != null && parsedEffective != null &&
        parsedFirstDay != null &&
        parsedCount != null && parsedCount in 1..600 &&
        parsedFinal !is BetragEingabe.Ungueltig &&
        parsedSpecial !is BetragEingabe.Ungueltig &&
        parsedBankStand !is BetragEingabe.Ungueltig

    Blatt(
        titel = existing?.lender ?: stringResource(R.string.manage_add_debt),
        onDismiss = onDismiss,
    ) {
        SheetError(error)
        OutlinedTextField(
            value = lender,
            onValueChange = { lender = it; error = null },
            label = { Text(stringResource(R.string.field_debt_lender)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        AuswahlEinzeln(
            label = stringResource(R.string.field_debt_kind),
            optionen = listOf(stringResource(R.string.debt_kind_loan), stringResource(R.string.debt_kind_installment)),
            gewaehlt = DebtKind.entries.indexOf(kind),
            onWahl = { kind = DebtKind.entries[it] },
        )
        Betragsfeld(
            label = stringResource(R.string.field_debt_principal),
            text = principalText,
            onTextChange = { principalText = it; error = null },
        )
        Betragsfeld(
            label = stringResource(R.string.field_debt_monthly_payment),
            text = paymentText,
            onTextChange = { paymentText = it; error = null },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Raster.Eng)) {
            OutlinedTextField(
                value = nominalText,
                onValueChange = { nominalText = it; error = null },
                label = { Text(stringResource(R.string.field_debt_nominal_rate)) },
                singleLine = true,
                isError = parsedNominal == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = effectiveText,
                onValueChange = { effectiveText = it; error = null },
                label = { Text(stringResource(R.string.field_debt_effective_rate)) },
                singleLine = true,
                isError = parsedEffective == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Raster.Eng)) {
            OutlinedTextField(
                value = firstDayText,
                onValueChange = { firstDayText = it; error = null },
                label = { Text(stringResource(R.string.field_debt_first_day)) },
                singleLine = true,
                isError = parsedFirstDay == null,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = countText,
                onValueChange = { countText = it; error = null },
                label = { Text(stringResource(R.string.field_debt_count)) },
                singleLine = true,
                isError = parsedCount == null || parsedCount !in 1..600,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        Betragsfeld(
            label = stringResource(R.string.field_debt_final_payment),
            text = finalText,
            onTextChange = { finalText = it; error = null },
        )
        Betragsfeld(
            label = stringResource(R.string.field_debt_special),
            text = specialText,
            onTextChange = { specialText = it; error = null },
        )
        Betragsfeld(
            label = stringResource(R.string.field_debt_bank_stand),
            text = bankStandText,
            onTextChange = { bankStandText = it; error = null },
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it; error = null },
            label = { Text(stringResource(R.string.field_note)) },
            modifier = Modifier.fillMaxWidth(),
        )
        val archiveErrorText = stringResource(R.string.error_archive_failed)
        val saveErrorText = stringResource(R.string.error_save_failed)
        val debtStandErrorText = stringResource(R.string.error_debt_stand_save_failed)
        SheetButtons(
            busy = busy,
            saveEnabled = valid,
            onCancel = onDismiss,
            isActive = existing?.active,
            onToggleActive = existing?.let { debt ->
                {
                    busy = true
                    scope.launch {
                        val res = repository.setDebtActive(debt.id, !debt.active, debt)
                        busy = false
                        when (res) {
                            is EditResult.Success -> onSaved()
                            is EditResult.Failure -> error = res.message ?: archiveErrorText
                        }
                    }
                }
            },
            onSave = {
                val principal = (parsedPrincipal as? BetragEingabe.Gueltig)?.cents ?: return@SheetButtons
                val payment = (parsedPayment as? BetragEingabe.Gueltig)?.cents ?: return@SheetButtons
                val nom = parsedNominal ?: return@SheetButtons
                val eff = parsedEffective ?: return@SheetButtons
                val firstDay = parsedFirstDay ?: return@SheetButtons
                val count = parsedCount ?: return@SheetButtons
                busy = true
                scope.launch {
                    val res = repository.saveDebt(
                        DebtInputRequest(
                            id = existing?.id,
                            lender = lender,
                            kind = kind,
                            principalCents = principal,
                            nominalRateBps = nom,
                            effectiveRateBps = eff,
                            monthlyPaymentCents = payment,
                            firstPaymentDay = firstDay,
                            paymentCount = count,
                            finalPaymentCents = (parsedFinal as? BetragEingabe.Gueltig)?.cents,
                            specialRepaymentYearlyCents = (parsedSpecial as? BetragEingabe.Gueltig)?.cents,
                            note = note.takeIf { it.isNotBlank() },
                            order = existing?.order,
                            expected = existing,
                        ),
                    )
                    when (res) {
                        is EditResult.Failure -> {
                            busy = false
                            error = res.message ?: saveErrorText
                        }
                        is EditResult.Success -> {
                            val bankCents = (parsedBankStand as? BetragEingabe.Gueltig)?.cents
                            val shouldRecordStand = bankCents != null &&
                                (existing == null || bankCents != existing.stand?.balanceCents)
                            if (shouldRecordStand) {
                                val standRes = repository.recordStands(
                                    RecordStandsRequest(
                                        day = today,
                                        debts = listOf(
                                            DebtStandEntry(
                                                id = res.value,
                                                balanceCents = bankCents,
                                                payoffQuoteCents = existing?.stand?.payoffQuoteCents,
                                                expected = existing?.stand,
                                            ),
                                        ),
                                    ),
                                )
                                busy = false
                                when (standRes) {
                                    is EditResult.Success -> onSaved()
                                    is EditResult.Failure -> error = standRes.message ?: debtStandErrorText
                                }
                            } else {
                                busy = false
                                onSaved()
                            }
                        }
                    }
                }
            },
        )
    }
}

@Composable
fun DebtBankStandSheet(
    debt: EditableDebt,
    suggestedBalanceCents: Long?,
    today: LocalDate,
    repository: FinanceRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = onDismiss,
) {
    val scope = rememberCoroutineScope()
    var balanceText by rememberSaveable {
        mutableStateOf(
            (debt.stand?.balanceCents ?: suggestedBalanceCents)?.let(::centsToInputText).orEmpty(),
        )
    }
    var payoffText by rememberSaveable {
        mutableStateOf(debt.stand?.payoffQuoteCents?.let(::centsToInputText).orEmpty())
    }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedBalance = parseBetrag(balanceText)
    val parsedPayoff = parseBetrag(payoffText)

    Blatt(titel = "${debt.lender} · ${stringResource(R.string.debt_record_stand)}", onDismiss = onDismiss) {
        SheetError(error)
        Betragsfeld(
            label = stringResource(R.string.stands_field_debt_balance),
            text = balanceText,
            onTextChange = { balanceText = it; error = null },
            hint = stringResource(R.string.stands_hint_debt),
        )
        Betragsfeld(
            label = stringResource(R.string.stands_field_payoff_quote),
            text = payoffText,
            onTextChange = { payoffText = it; error = null },
        )
        val saveErrorText = stringResource(R.string.error_save_failed)
        SheetButtons(
            busy = busy,
            saveEnabled = parsedBalance is BetragEingabe.Gueltig && parsedBalance.cents >= 0L && parsedPayoff !is BetragEingabe.Ungueltig,
            onCancel = onDismiss,
            onSave = {
                val cents = (parsedBalance as? BetragEingabe.Gueltig)?.cents ?: return@SheetButtons
                busy = true
                scope.launch {
                    val res = repository.recordStands(
                        RecordStandsRequest(
                            day = today,
                            debts = listOf(
                                DebtStandEntry(
                                    id = debt.id,
                                    balanceCents = cents,
                                    payoffQuoteCents = (parsedPayoff as? BetragEingabe.Gueltig)?.cents,
                                    expected = debt.stand,
                                ),
                            ),
                        ),
                    )
                    busy = false
                    when (res) {
                        is EditResult.Success -> onSaved()
                        is EditResult.Failure -> error = res.message ?: saveErrorText
                    }
                }
            },
        )
    }
}

/**
 * Lokaler Kalorienrechner nach Mifflin-St Jeor, gerundet auf 10 kcal.
 * Körperdaten werden ausschließlich flüchtig im UI-Zustand berechnet und nie gespeichert.
 */
fun mifflinStJeorKcal(weightKg: Int, heightCm: Int, ageYears: Int, female: Boolean, activityFactorX100: Int): Int? {
    if (weightKg <= 0 || heightCm <= 0 || ageYears <= 0) return null
    val base = 10.0 * weightKg + 6.25 * heightCm - 5.0 * ageYears + if (female) -161.0 else 5.0
    val raw = base * (activityFactorX100 / 100.0)
    return ((raw / 10.0).roundToInt() * 10).coerceAtLeast(1)
}

@Composable
fun HouseholdMemberEditSheet(
    existing: EditableHouseholdMember?,
    repository: FinanceRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = onDismiss,
) {
    val scope = rememberCoroutineScope()
    var label by rememberSaveable { mutableStateOf(existing?.label.orEmpty()) }
    var kcalText by rememberSaveable { mutableStateOf(existing?.dailyKcal?.toString() ?: "2000") }
    var calcOpen by rememberSaveable { mutableStateOf(false) }
    var weightText by rememberSaveable { mutableStateOf("") }
    var heightText by rememberSaveable { mutableStateOf("") }
    var ageText by rememberSaveable { mutableStateOf("") }
    var femaleIdx by rememberSaveable { mutableIntStateOf(0) }
    var activityIdx by rememberSaveable { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val activityFactors = listOf(120, 138, 155, 173)
    val activityLabels = listOf(
        stringResource(R.string.calorie_activity_low),
        stringResource(R.string.calorie_activity_light),
        stringResource(R.string.calorie_activity_moderate),
        stringResource(R.string.calorie_activity_high),
    )
    val computedKcal = mifflinStJeorKcal(
        weightKg = weightText.toIntOrNull() ?: 0,
        heightCm = heightText.toIntOrNull() ?: 0,
        ageYears = ageText.toIntOrNull() ?: 0,
        female = femaleIdx == 1,
        activityFactorX100 = activityFactors[activityIdx],
    )
    val parsedKcal = kcalText.trim().toIntOrNull()

    Blatt(
        titel = existing?.label ?: stringResource(R.string.manage_add_household),
        onDismiss = onDismiss,
    ) {
        SheetError(error)
        OutlinedTextField(
            value = label,
            onValueChange = { label = it; error = null },
            label = { Text(stringResource(R.string.field_household_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = kcalText,
            onValueChange = { kcalText = it; error = null },
            label = { Text(stringResource(R.string.field_household_kcal)) },
            singleLine = true,
            isError = parsedKcal == null || parsedKcal <= 0,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            onClick = { calcOpen = !calcOpen },
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.calorie_calc_toggle)) }
        AnimatedVisibility(visible = calcOpen, enter = aufklappen(), exit = zuklappen()) {
            Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng)) {
                Text(stringResource(R.string.calorie_calc_note), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(Raster.Eng)) {
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { weightText = it },
                        label = { Text(stringResource(R.string.calorie_calc_weight)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = heightText,
                        onValueChange = { heightText = it },
                        label = { Text(stringResource(R.string.calorie_calc_height)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = ageText,
                        onValueChange = { ageText = it },
                        label = { Text(stringResource(R.string.calorie_calc_age)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                AuswahlEinzeln(
                    label = stringResource(R.string.calorie_calc_variant),
                    optionen = listOf(stringResource(R.string.calorie_calc_male), stringResource(R.string.calorie_calc_female)),
                    gewaehlt = femaleIdx,
                    onWahl = { femaleIdx = it },
                )
                AuswahlEinzeln(
                    label = stringResource(R.string.calorie_calc_activity),
                    optionen = activityLabels,
                    gewaehlt = activityIdx,
                    onWahl = { activityIdx = it },
                )
                if (computedKcal != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.calorie_calc_result, computedKcal), style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { kcalText = computedKcal.toString(); calcOpen = false },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.calorie_calc_apply)) }
                    }
                }
            }
        }
        val archiveErrorText = stringResource(R.string.error_archive_failed)
        val saveErrorText = stringResource(R.string.error_save_failed)
        SheetButtons(
            busy = busy,
            saveEnabled = label.isNotBlank() && parsedKcal != null && parsedKcal > 0,
            onCancel = onDismiss,
            isActive = existing?.active,
            onToggleActive = existing?.let { member ->
                {
                    busy = true
                    scope.launch {
                        val res = repository.setHouseholdMemberActive(member.id, !member.active, member)
                        busy = false
                        when (res) {
                            is EditResult.Success -> onSaved()
                            is EditResult.Failure -> error = res.message ?: archiveErrorText
                        }
                    }
                }
            },
            onSave = {
                val kcal = parsedKcal ?: return@SheetButtons
                busy = true
                scope.launch {
                    val res = repository.saveHouseholdMember(
                        HouseholdMemberInputRequest(
                            id = existing?.id,
                            label = label,
                            dailyKcal = kcal,
                            expected = existing,
                        ),
                    )
                    busy = false
                    when (res) {
                        is EditResult.Success -> onSaved()
                        is EditResult.Failure -> error = res.message ?: saveErrorText
                    }
                }
            },
        )
    }
}
