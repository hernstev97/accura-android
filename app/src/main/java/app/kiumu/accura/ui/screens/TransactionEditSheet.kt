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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kiumu.accura.ui.katalog.StackedFontScale
import app.kiumu.accura.R
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.FinanceRepository
import app.kiumu.accura.data.TransactionInputRequest
import app.kiumu.accura.data.kern.CalendarKern
import app.kiumu.accura.data.model.EditableAccount
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionSource
import app.kiumu.accura.data.model.TransactionStatus
import app.kiumu.accura.data.model.TransactionView
import app.kiumu.accura.ui.format.BetragEingabe
import app.kiumu.accura.ui.format.parseBetrag
import app.kiumu.accura.ui.katalog.AuswahlEinzeln
import app.kiumu.accura.ui.katalog.Betragsfeld
import app.kiumu.accura.ui.katalog.Blatt
import app.kiumu.accura.ui.katalog.HinweisKarte
import app.kiumu.accura.ui.theme.Raster
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
internal fun standardSpendingCategories(): List<String> = listOf(
    stringResource(R.string.category_groceries),
    stringResource(R.string.category_dining_out),
    stringResource(R.string.category_transport),
    stringResource(R.string.category_housing),
    stringResource(R.string.category_leisure),
    stringResource(R.string.category_subscriptions),
    stringResource(R.string.category_health),
    stringResource(R.string.category_income),
    stringResource(R.string.category_other),
)

/**
 * Unteres Blatt zur schnellen Erfassung oder Bearbeitung einer täglichen Ausgabe bzw. eines Eingangs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionEditSheet(
    existing: TransactionView?,
    accounts: List<EditableAccount>,
    today: LocalDate,
    repository: FinanceRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = onDismiss,
) {
    val scope = rememberCoroutineScope()
    val categories = standardSpendingCategories()
    val defaultExpenseCategory = stringResource(R.string.category_groceries)
    val defaultIncomeCategory = stringResource(R.string.category_income)

    var direction by rememberSaveable { mutableStateOf(existing?.direction ?: TransactionDirection.EXPENSE) }
    var amountText by rememberSaveable { mutableStateOf(existing?.let { centsToInputText(it.amountCents) }.orEmpty()) }
    var merchant by rememberSaveable { mutableStateOf(existing?.merchant.orEmpty()) }
    var category by rememberSaveable {
        mutableStateOf(
            existing?.category ?: if (direction == TransactionDirection.INCOME) defaultIncomeCategory else defaultExpenseCategory,
        )
    }
    var dayText by rememberSaveable { mutableStateOf((existing?.day ?: today).toString()) }
    var accountId by rememberSaveable { mutableStateOf(existing?.accountId) }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var rememberRule by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedAmount = parseBetrag(amountText)
    val amountValid = parsedAmount is BetragEingabe.Gueltig && parsedAmount.cents > 0L
    val parsedDay = CalendarKern.parseStrictDay(dayText)
    val activeAccounts = remember(accounts) { accounts.filter { it.active } }

    Blatt(
        titel = if (existing != null) stringResource(R.string.spending_edit_title) else stringResource(R.string.spending_add_title),
        onDismiss = onDismiss,
    ) {
        if (error != null) {
            HinweisKarte(title = stringResource(R.string.error_title), text = error.orEmpty())
        }
        AuswahlEinzeln(
            label = stringResource(R.string.spending_field_direction),
            optionen = listOf(
                stringResource(R.string.spending_direction_expense),
                stringResource(R.string.spending_direction_income),
            ),
            gewaehlt = if (direction == TransactionDirection.EXPENSE) 0 else 1,
            onWahl = { idx ->
                val nextDir = if (idx == 0) TransactionDirection.EXPENSE else TransactionDirection.INCOME
                if (existing == null && nextDir != direction) {
                    if (nextDir == TransactionDirection.INCOME && category == defaultExpenseCategory) {
                        category = defaultIncomeCategory
                    } else if (nextDir == TransactionDirection.EXPENSE && category == defaultIncomeCategory) {
                        category = defaultExpenseCategory
                    }
                }
                direction = nextDir
                error = null
            },
        )
        Betragsfeld(
            label = stringResource(R.string.spending_field_amount),
            text = amountText,
            onTextChange = { amountText = it; error = null },
        )
        OutlinedTextField(
            value = merchant,
            onValueChange = { merchant = it; error = null },
            label = { Text(stringResource(R.string.spending_field_merchant)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = category,
            onValueChange = { category = it; error = null },
            label = { Text(stringResource(R.string.spending_field_category)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            categories.forEach { suggestion ->
                FilterChip(
                    selected = category.trim().equals(suggestion, ignoreCase = true),
                    onClick = { category = suggestion; error = null },
                    label = { Text(suggestion) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        OutlinedTextField(
            value = dayText,
            onValueChange = { dayText = it; error = null },
            label = { Text(stringResource(R.string.spending_field_day)) },
            singleLine = true,
            isError = parsedDay == null,
            supportingText = if (parsedDay == null) {
                { Text(stringResource(R.string.spending_field_day_error)) }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (activeAccounts.isNotEmpty()) {
            Text(stringResource(R.string.spending_field_account), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = accountId == null,
                    onClick = { accountId = null },
                    label = { Text(stringResource(R.string.spending_account_none)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                activeAccounts.forEach { acc ->
                    FilterChip(
                        selected = accountId == acc.id,
                        onClick = { accountId = acc.id },
                        label = { Text(acc.name) },
                        modifier = Modifier.heightIn(min = 48.dp),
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = rememberRule, role = Role.Checkbox, onValueChange = { rememberRule = it }),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(checked = rememberRule, onCheckedChange = null)
            Text(stringResource(R.string.spending_draft_remember_rule), style = MaterialTheme.typography.bodyMedium)
        }

        val saveErrorText = stringResource(R.string.error_save_failed)
        val stacked = LocalDensity.current.fontScale >= StackedFontScale
        val onSaveClick: () -> Unit = {
            val cents = (parsedAmount as? BetragEingabe.Gueltig)?.cents
            val day = parsedDay
            if (cents != null && day != null) {
                busy = true
                scope.launch {
                    val res = repository.saveTransaction(
                        TransactionInputRequest(
                            id = existing?.id,
                            amountCents = cents,
                            direction = direction,
                            merchant = merchant,
                            category = category,
                            day = day,
                            source = existing?.source ?: TransactionSource.MANUAL,
                            status = TransactionStatus.CONFIRMED,
                            accountId = accountId,
                            note = note,
                            saveMerchantRule = rememberRule,
                            expected = existing,
                        ),
                    )
                    busy = false
                    when (res) {
                        is EditResult.Success -> onSaved()
                        is EditResult.Failure -> error = res.message ?: saveErrorText
                    }
                }
            }
        }
        val canSave = !busy && amountValid && merchant.isNotBlank() && category.isNotBlank() && parsedDay != null
        Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng), modifier = Modifier.fillMaxWidth()) {
            if (stacked) {
                Button(
                    onClick = onSaveClick,
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.action_save)) }
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.action_cancel)) }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Raster.Eng), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !busy,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.action_cancel)) }
                    Button(
                        onClick = onSaveClick,
                        enabled = canSave,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.action_save)) }
                }
            }
            if (existing != null) {
                val targetStatus = if (existing.status == TransactionStatus.DISMISSED) {
                    TransactionStatus.CONFIRMED
                } else {
                    TransactionStatus.DISMISSED
                }
                TextButton(
                    onClick = {
                        busy = true
                        scope.launch {
                            val res = repository.setTransactionStatus(existing.id, targetStatus, existing)
                            busy = false
                            when (res) {
                                is EditResult.Success -> onSaved()
                                is EditResult.Failure -> error = res.message ?: saveErrorText
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(
                        stringResource(
                            if (existing.status == TransactionStatus.DISMISSED) {
                                R.string.spending_action_restore
                            } else {
                                R.string.spending_action_dismiss
                            },
                        ),
                    )
                }
            }
        }
    }
}
