package app.kiumu.accura.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.kiumu.accura.R
import app.kiumu.accura.data.AccountInputRequest
import app.kiumu.accura.data.BudgetItemInputRequest
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.FinanceRepository
import app.kiumu.accura.data.PocketInputRequest
import app.kiumu.accura.data.UpdateSettingsRequest
import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.EditableRecords
import app.kiumu.accura.data.model.Necessity
import app.kiumu.accura.ui.format.BetragEingabe
import app.kiumu.accura.ui.format.formatCents
import app.kiumu.accura.ui.format.parseBetrag
import app.kiumu.accura.ui.katalog.Ansicht
import app.kiumu.accura.ui.katalog.AuswahlMehrere
import app.kiumu.accura.ui.katalog.Betragsfeld
import app.kiumu.accura.ui.katalog.GruppenZeileInnen
import app.kiumu.accura.ui.katalog.HinweisKarte
import app.kiumu.accura.ui.katalog.Kachel
import app.kiumu.accura.ui.katalog.ListenZeile
import app.kiumu.accura.ui.katalog.Listengruppe
import app.kiumu.accura.ui.katalog.PillenKnopf
import app.kiumu.accura.ui.katalog.Schrittanzeige
import app.kiumu.accura.ui.theme.Raster
import java.time.LocalDate
import kotlinx.coroutines.launch

private data class BudgetTemplate(
    @StringRes val labelRes: Int,
    val necessity: Necessity,
    @StringRes val categoryRes: Int,
    val kind: BudgetKind,
    @StringRes val contractTypeRes: Int? = null,
)

private val accountTemplates = listOf(
    R.string.template_account_checking to AccountKind.BANK,
    R.string.template_account_savings to AccountKind.BANK,
    R.string.template_account_cash to AccountKind.CASH,
)

private val pocketTemplates = listOf(
    R.string.template_pocket_housing,
    R.string.template_pocket_travel,
    R.string.template_pocket_gifts,
)

private val budgetTemplates = listOf(
    BudgetTemplate(R.string.template_budget_rent, Necessity.ESSENTIAL, R.string.category_housing, BudgetKind.EXPENSE),
    BudgetTemplate(R.string.template_budget_electricity, Necessity.ESSENTIAL, R.string.category_housing, BudgetKind.EXPENSE),
    BudgetTemplate(R.string.template_budget_groceries, Necessity.ESSENTIAL, R.string.category_groceries, BudgetKind.EXPENSE),
    BudgetTemplate(R.string.template_budget_mobility, Necessity.NECESSARY, R.string.category_mobility, BudgetKind.EXPENSE),
    BudgetTemplate(R.string.template_budget_internet, Necessity.NECESSARY, R.string.category_contract, BudgetKind.EXPENSE),
    BudgetTemplate(R.string.template_budget_liability, Necessity.NECESSARY, R.string.category_insurance, BudgetKind.EXPENSE),
    BudgetTemplate(R.string.template_budget_stream_video, Necessity.OPTIONAL, R.string.category_subscription, BudgetKind.EXPENSE, R.string.template_contract_streaming),
    BudgetTemplate(R.string.template_budget_stream_music, Necessity.OPTIONAL, R.string.category_subscription, BudgetKind.EXPENSE, R.string.template_contract_streaming),
    BudgetTemplate(R.string.template_budget_fitness, Necessity.WORTHWHILE, R.string.category_subscription, BudgetKind.EXPENSE),
    BudgetTemplate(R.string.template_budget_emergency, Necessity.NECESSARY, R.string.category_reserve, BudgetKind.RESERVE),
)

/**
 * Geführte Ersterfassung in sechs Schritten (Plan, Abschnitt „Erfassen, so einfach wie möglich“).
 * Jeder Schritt schreibt direkt in die lokale Datenbank und ist jederzeit unterbrechbar („Später“).
 */
@Composable
fun ErsterfassungScreen(
    records: EditableRecords,
    today: LocalDate,
    repository: FinanceRepository,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    val scope = rememberCoroutineScope()
    val saveErrorText = stringResource(R.string.error_save_failed)
    var error by remember { mutableStateOf<String?>(null) }

    var showAccountSheet by remember { mutableStateOf(false) }
    var showPocketSheet by remember { mutableStateOf(false) }
    var showBudgetSheet by remember { mutableStateOf(false) }
    var showDebtSheet by remember { mutableStateOf(false) }
    var showHouseholdSheet by remember { mutableStateOf(false) }

    val activeAccounts = records.accounts.filter { it.active }
    val activePockets = records.pockets.filter { it.active }
    val activeBudget = records.budgetItems.filter { it.active }
    val activeDebts = records.debts.filter { it.active }
    val activeMembers = records.householdMembers.filter { it.active }

    val topicTitle = stringResource(
        when (step) {
            1 -> R.string.setup_topic_income
            2 -> R.string.setup_topic_accounts
            3 -> R.string.setup_topic_pockets
            4 -> R.string.setup_topic_budget
            5 -> R.string.setup_topic_debts
            else -> R.string.setup_topic_household
        },
    )

    Ansicht(banner = {}, modifier = modifier) {
        Schrittanzeige(
            nummer = step,
            gesamt = 6,
            thema = topicTitle,
            onZurueck = if (step > 1) { { step -= 1; error = null } } else null,
            onSpaeter = onExit,
        )
        if (error != null) HinweisKarte(title = stringResource(R.string.error_title), text = error.orEmpty())

        when (step) {
            1 -> {
                var incomeText by rememberSaveable {
                    mutableStateOf(records.settings?.monthlyIncomeCents?.let(::centsToInputText).orEmpty())
                }
                var salaryText by rememberSaveable {
                    mutableStateOf(records.settings?.salaryDay?.toString().orEmpty())
                }
                val parsedIncome = parseBetrag(incomeText)
                val parsedSalary = salaryText.trim().let { if (it.isEmpty()) null else it.toIntOrNull() }
                val valid = (parsedIncome is BetragEingabe.Leer || (parsedIncome is BetragEingabe.Gueltig && parsedIncome.cents >= 0L)) &&
                    (salaryText.trim().isEmpty() || (parsedSalary != null && parsedSalary in 1..31))

                Text(stringResource(R.string.setup_income_lead), style = MaterialTheme.typography.bodyMedium)
                Kachel(modifier = Modifier.fillMaxWidth()) {
                    Betragsfeld(
                        label = stringResource(R.string.field_income_monthly),
                        text = incomeText,
                        onTextChange = { incomeText = it; error = null },
                    )
                    OutlinedTextField(
                        value = salaryText,
                        onValueChange = { salaryText = it; error = null },
                        label = { Text(stringResource(R.string.field_salary_day)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Button(
                    onClick = {
                        scope.launch {
                            val res = repository.updateSettings(
                                UpdateSettingsRequest(
                                    monthlyIncomeCents = (parsedIncome as? BetragEingabe.Gueltig)?.cents,
                                    salaryDay = parsedSalary,
                                    expected = records.settings,
                                ),
                            )
                            when (res) {
                                is EditResult.Success -> step = 2
                                is EditResult.Failure -> error = res.message ?: saveErrorText
                            }
                        }
                    },
                    enabled = valid,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.action_next)) }
            }

            2 -> {
                var selected by remember { mutableStateOf(setOf<Int>()) }
                Text(stringResource(R.string.setup_accounts_lead), style = MaterialTheme.typography.bodyMedium)
                if (activeAccounts.isNotEmpty()) {
                    Listengruppe {
                        activeAccounts.forEach { acc ->
                            zeile {
                                ListenZeile(
                                    title = acc.name,
                                    supporting = acc.stand?.let { formatCents(it.balanceCents) }
                                        ?: stringResource(R.string.account_no_stand),
                                    innen = GruppenZeileInnen,
                                )
                            }
                        }
                    }
                }
                Kachel(modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.setup_templates_accounts), style = MaterialTheme.typography.titleSmall)
                    val resolvedAccountTemplates = accountTemplates.map { (resId, kind) -> stringResource(resId) to kind }
                    AuswahlMehrere(
                        optionen = resolvedAccountTemplates.map { it.first },
                        gewaehlt = selected,
                        onUmschalten = { idx, on -> selected = if (on) selected + idx else selected - idx },
                    )
                    if (selected.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    selected.sorted().forEach { idx ->
                                        val (name, kind) = resolvedAccountTemplates[idx]
                                        if (activeAccounts.none { it.name.equals(name, ignoreCase = true) }) {
                                            repository.saveAccount(AccountInputRequest(name = name, kind = kind))
                                        }
                                    }
                                    selected = emptySet()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.setup_templates_apply)) }
                    }
                }
                OutlinedButton(
                    onClick = { showAccountSheet = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.manage_add_account)) }
                Button(
                    onClick = { step = 3 },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.action_next)) }
            }

            3 -> {
                var selected by remember { mutableStateOf(setOf<Int>()) }
                Text(stringResource(R.string.setup_pockets_lead), style = MaterialTheme.typography.bodyMedium)
                if (activePockets.isNotEmpty()) {
                    Listengruppe {
                        activePockets.forEach { pocket ->
                            zeile { ListenZeile(title = pocket.name, innen = GruppenZeileInnen) }
                        }
                    }
                }
                if (activeAccounts.isNotEmpty()) {
                    Kachel(modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.setup_templates_pockets), style = MaterialTheme.typography.titleSmall)
                        val resolvedPocketNames = pocketTemplates.map { stringResource(it) }
                        AuswahlMehrere(
                            optionen = resolvedPocketNames,
                            gewaehlt = selected,
                            onUmschalten = { idx, on -> selected = if (on) selected + idx else selected - idx },
                        )
                        if (selected.isNotEmpty()) {
                            val defaultAccountId = activeAccounts.first().id
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        selected.sorted().forEach { idx ->
                                            val name = resolvedPocketNames[idx]
                                            if (activePockets.none { it.name.equals(name, ignoreCase = true) }) {
                                                repository.savePocket(PocketInputRequest(accountId = defaultAccountId, name = name))
                                            }
                                        }
                                        selected = emptySet()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) { Text(stringResource(R.string.setup_templates_apply)) }
                        }
                    }
                    OutlinedButton(
                        onClick = { showPocketSheet = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.manage_add_pocket)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Raster.Eng), modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { step = 4 }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.action_skip))
                    }
                    Button(onClick = { step = 4 }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.action_next))
                    }
                }
            }

            4 -> {
                var selected by remember { mutableStateOf(setOf<Int>()) }
                Text(stringResource(R.string.setup_budget_lead), style = MaterialTheme.typography.bodyMedium)
                if (activeBudget.isNotEmpty()) {
                    Listengruppe {
                        activeBudget.forEach { item ->
                            zeile {
                                ListenZeile(
                                    title = item.label,
                                    supporting = item.category,
                                    amountCents = item.monthlyAmountCents,
                                    innen = GruppenZeileInnen,
                                )
                            }
                        }
                    }
                }
                Kachel(modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.setup_templates_budget), style = MaterialTheme.typography.titleSmall)
                    val resolvedBudgetTemplates = budgetTemplates.map { tpl ->
                        Triple(
                            stringResource(tpl.labelRes),
                            stringResource(tpl.categoryRes),
                            tpl.contractTypeRes?.let { stringResource(it) },
                        ) to tpl
                    }
                    AuswahlMehrere(
                        optionen = resolvedBudgetTemplates.map { it.first.first },
                        gewaehlt = selected,
                        onUmschalten = { idx, on -> selected = if (on) selected + idx else selected - idx },
                    )
                    if (selected.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    selected.sorted().forEach { idx ->
                                        val (texts, tpl) = resolvedBudgetTemplates[idx]
                                        val (tplLabel, tplCategory, tplContractType) = texts
                                        if (activeBudget.none { it.label.equals(tplLabel, ignoreCase = true) }) {
                                            repository.saveBudgetItem(
                                                BudgetItemInputRequest(
                                                    label = tplLabel,
                                                    monthlyAmountCents = 0L,
                                                    necessity = tpl.necessity,
                                                    kind = tpl.kind,
                                                    category = tplCategory,
                                                    contractType = tplContractType,
                                                ),
                                            )
                                        }
                                    }
                                    selected = emptySet()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.setup_templates_apply)) }
                    }
                }
                OutlinedButton(
                    onClick = { showBudgetSheet = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.manage_add_budget)) }
                Button(
                    onClick = { step = 5 },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.action_next)) }
            }

            5 -> {
                Text(stringResource(R.string.setup_debts_lead), style = MaterialTheme.typography.bodyMedium)
                if (activeDebts.isNotEmpty()) {
                    Listengruppe {
                        activeDebts.forEach { debt ->
                            zeile {
                                ListenZeile(
                                    title = debt.lender,
                                    supporting = pluralStringResource(R.plurals.payments_count, debt.paymentCount, debt.paymentCount),
                                    amountCents = debt.monthlyPaymentCents,
                                    innen = GruppenZeileInnen,
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { showDebtSheet = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.manage_add_debt)) }
                Row(horizontalArrangement = Arrangement.spacedBy(Raster.Eng), modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { step = 6 }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.action_skip))
                    }
                    Button(onClick = { step = 6 }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.action_next))
                    }
                }
            }

            else -> {
                Text(stringResource(R.string.setup_household_lead), style = MaterialTheme.typography.bodyMedium)
                if (activeMembers.isNotEmpty()) {
                    Listengruppe {
                        activeMembers.forEach { member ->
                            zeile {
                                ListenZeile(
                                    title = member.label,
                                    supporting = stringResource(R.string.household_daily_kcal, member.dailyKcal),
                                    innen = GruppenZeileInnen,
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { showHouseholdSheet = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.manage_add_household)) }
                PillenKnopf(
                    text = stringResource(R.string.setup_finish),
                    onClick = onExit,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showAccountSheet) {
        AccountEditSheet(null, today, repository, onDismiss = { showAccountSheet = false })
    }
    if (showPocketSheet) {
        PocketEditSheet(null, activeAccounts, today, repository, onDismiss = { showPocketSheet = false })
    }
    if (showBudgetSheet) {
        BudgetItemEditSheet(null, repository, onDismiss = { showBudgetSheet = false })
    }
    if (showDebtSheet) {
        DebtEditSheet(null, today, repository, onDismiss = { showDebtSheet = false })
    }
    if (showHouseholdSheet) {
        HouseholdMemberEditSheet(null, repository, onDismiss = { showHouseholdSheet = false })
    }
}
