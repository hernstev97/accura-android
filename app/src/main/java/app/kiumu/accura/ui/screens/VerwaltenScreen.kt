package app.kiumu.accura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kiumu.accura.R
import app.kiumu.accura.data.FinanceRepository
import app.kiumu.accura.data.model.EditableAccount
import app.kiumu.accura.data.model.EditableBudgetItem
import app.kiumu.accura.data.model.EditableDebt
import app.kiumu.accura.data.model.EditableHouseholdMember
import app.kiumu.accura.data.model.EditablePocket
import app.kiumu.accura.data.model.EditableRecords
import app.kiumu.accura.ui.format.formatCents
import app.kiumu.accura.ui.katalog.Abschnitt
import app.kiumu.accura.ui.katalog.Ansicht
import app.kiumu.accura.ui.katalog.AuswahlEinzeln
import app.kiumu.accura.ui.katalog.BankIcon
import app.kiumu.accura.ui.katalog.CashIcon
import app.kiumu.accura.ui.katalog.GruppenZeileInnen
import app.kiumu.accura.ui.katalog.HouseholdIcon
import app.kiumu.accura.ui.katalog.IconScheibe
import app.kiumu.accura.ui.katalog.Kopfzeile
import app.kiumu.accura.ui.katalog.ListenZeile
import app.kiumu.accura.ui.katalog.Listengruppe
import app.kiumu.accura.ui.katalog.Marke
import app.kiumu.accura.ui.katalog.Tone
import app.kiumu.accura.ui.katalog.TrendingDownIcon
import app.kiumu.accura.ui.katalog.WalletIcon
import app.kiumu.accura.ui.theme.Raster
import java.time.LocalDate

private sealed interface ActiveEditor {
    data object Settings : ActiveEditor
    data class Account(val existing: EditableAccount?) : ActiveEditor
    data class Pocket(val existing: EditablePocket?) : ActiveEditor
    data class BudgetItem(val existing: EditableBudgetItem?) : ActiveEditor
    data class Debt(val existing: EditableDebt?) : ActiveEditor
    data class Household(val existing: EditableHouseholdMember?) : ActiveEditor
}

/**
 * Vollständige Pflege-Oberfläche für Einkommen, Konten, Pockets, Budgetposten, Kredite und Haushalt,
 * inklusive Archiv-Ansicht und Wiederherstellung.
 */
@Composable
fun VerwaltenScreen(
    records: EditableRecords,
    today: LocalDate,
    repository: FinanceRepository,
    modifier: Modifier = Modifier,
) {
    var filterTab by rememberSaveable { mutableIntStateOf(0) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var activeEditor by remember { mutableStateOf<ActiveEditor?>(null) }

    val accountNames = remember(records.accounts) { records.accounts.associate { it.id to it.name } }
    val activeAccounts = remember(records.accounts) { records.accounts.filter { it.active } }

    val accounts = records.accounts.filter { showArchived || it.active }
    val pockets = records.pockets.filter { showArchived || it.active }
    val budgetItems = records.budgetItems.filter { showArchived || it.active }
    val debts = records.debts.filter { showArchived || it.active }
    val members = records.householdMembers.filter { showArchived || it.active }

    Ansicht(banner = {}, modifier = modifier) {
        Kopfzeile(
            titel = stringResource(R.string.manage_title),
            untertitel = stringResource(R.string.manage_subtitle),
        )
        AuswahlEinzeln(
            label = stringResource(R.string.manage_title),
            optionen = listOf(
                stringResource(R.string.manage_tab_all),
                stringResource(R.string.manage_tab_accounts),
                stringResource(R.string.manage_tab_budget),
                stringResource(R.string.manage_tab_debts),
                stringResource(R.string.manage_tab_household),
            ),
            gewaehlt = filterTab,
            onWahl = { filterTab = it },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = showArchived,
                    role = Role.Switch,
                    onValueChange = { showArchived = it },
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.manage_show_archived))
            Switch(checked = showArchived, onCheckedChange = null)
        }

        if (filterTab == 0 || filterTab == 1) {
            Abschnitt(stringResource(R.string.manage_income_title))
            val settings = records.settings
            val incomeSummary = when {
                settings?.monthlyIncomeCents != null && settings.salaryDay != null ->
                    stringResource(R.string.manage_income_set, formatCents(settings.monthlyIncomeCents), settings.salaryDay)
                settings?.monthlyIncomeCents != null ->
                    stringResource(R.string.manage_income_only, formatCents(settings.monthlyIncomeCents))
                settings?.salaryDay != null ->
                    stringResource(R.string.manage_salary_only, settings.salaryDay)
                else -> stringResource(R.string.manage_income_unset)
            }
            Listengruppe {
                zeile {
                    ListenZeile(
                        title = stringResource(R.string.manage_income_title),
                        supporting = incomeSummary,
                        innen = GruppenZeileInnen,
                        onClick = { activeEditor = ActiveEditor.Settings },
                        onClickLabel = stringResource(R.string.action_edit),
                    )
                }
            }

            Abschnitt(stringResource(R.string.section_accounts))
            if (accounts.isNotEmpty()) {
                Listengruppe {
                    accounts.forEach { acc ->
                        zeile {
                            val icon = when (acc.kind) {
                                app.kiumu.accura.data.model.AccountKind.BANK -> BankIcon
                                app.kiumu.accura.data.model.AccountKind.WALLET -> WalletIcon
                                app.kiumu.accura.data.model.AccountKind.CASH -> CashIcon
                            }
                            ListenZeile(
                                title = acc.name,
                                supporting = acc.stand?.let { formatCents(it.balanceCents) }
                                    ?: stringResource(R.string.account_no_stand),
                                leading = { IconScheibe(icon, Tone.Neutral) },
                                trailing = if (!acc.active) { { Marke(stringResource(R.string.manage_archived_badge)) } } else null,
                                innen = GruppenZeileInnen,
                                onClick = { activeEditor = ActiveEditor.Account(acc) },
                                onClickLabel = stringResource(R.string.action_edit),
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { activeEditor = ActiveEditor.Account(null) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.manage_add_account)) }

            Abschnitt(stringResource(R.string.section_pockets))
            if (pockets.isNotEmpty()) {
                Listengruppe {
                    pockets.forEach { pocket ->
                        zeile {
                            val parent = accountNames[pocket.accountId].orEmpty()
                            ListenZeile(
                                title = pocket.name,
                                supporting = listOfNotNull(
                                    stringResource(R.string.manage_pocket_parent, parent),
                                    pocket.stand?.let { formatCents(it.balanceCents) },
                                ).joinToString(" · "),
                                trailing = if (!pocket.active) { { Marke(stringResource(R.string.manage_archived_badge)) } } else null,
                                innen = GruppenZeileInnen,
                                onClick = { activeEditor = ActiveEditor.Pocket(pocket) },
                                onClickLabel = stringResource(R.string.action_edit),
                            )
                        }
                    }
                }
            }
            if (activeAccounts.isNotEmpty()) {
                OutlinedButton(
                    onClick = { activeEditor = ActiveEditor.Pocket(null) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.manage_add_pocket)) }
            }
        }

        if (filterTab == 0 || filterTab == 2) {
            Abschnitt(stringResource(R.string.nav_budget))
            if (budgetItems.isNotEmpty()) {
                Listengruppe {
                    budgetItems.forEach { item ->
                        zeile {
                            ListenZeile(
                                title = item.label,
                                supporting = listOfNotNull(
                                    item.category,
                                    stringResource(item.necessity.labelResource()),
                                    item.dueDay?.let { stringResource(R.string.budget_due_day, it) },
                                ).joinToString(" · "),
                                amountCents = item.monthlyAmountCents,
                                trailing = if (!item.active) { { Marke(stringResource(R.string.manage_archived_badge)) } } else null,
                                innen = GruppenZeileInnen,
                                onClick = { activeEditor = ActiveEditor.BudgetItem(item) },
                                onClickLabel = stringResource(R.string.action_edit),
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { activeEditor = ActiveEditor.BudgetItem(null) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.manage_add_budget)) }
        }

        if (filterTab == 0 || filterTab == 3) {
            Abschnitt(stringResource(R.string.nav_debts))
            if (debts.isNotEmpty()) {
                Listengruppe {
                    debts.forEach { debt ->
                        zeile {
                            ListenZeile(
                                title = debt.lender,
                                supporting = pluralStringResource(R.plurals.payments_count, debt.paymentCount, debt.paymentCount),
                                amountCents = debt.monthlyPaymentCents,
                                leading = { IconScheibe(TrendingDownIcon, Tone.Debt) },
                                trailing = if (!debt.active) { { Marke(stringResource(R.string.manage_archived_badge)) } } else null,
                                innen = GruppenZeileInnen,
                                onClick = { activeEditor = ActiveEditor.Debt(debt) },
                                onClickLabel = stringResource(R.string.action_edit),
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { activeEditor = ActiveEditor.Debt(null) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.manage_add_debt)) }
        }

        if (filterTab == 0 || filterTab == 4) {
            Abschnitt(stringResource(R.string.setup_topic_household))
            if (members.isNotEmpty()) {
                Listengruppe {
                    members.forEach { member ->
                        zeile {
                            ListenZeile(
                                title = member.label,
                                supporting = stringResource(R.string.household_daily_kcal, member.dailyKcal),
                                leading = { IconScheibe(HouseholdIcon, Tone.Reserve) },
                                trailing = if (!member.active) { { Marke(stringResource(R.string.manage_archived_badge)) } } else null,
                                innen = GruppenZeileInnen,
                                onClick = { activeEditor = ActiveEditor.Household(member) },
                                onClickLabel = stringResource(R.string.action_edit),
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { activeEditor = ActiveEditor.Household(null) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.manage_add_household)) }
        }
    }

    when (val editor = activeEditor) {
        ActiveEditor.Settings -> SettingsEditSheet(
            current = records.settings,
            repository = repository,
            onDismiss = { activeEditor = null },
        )
        is ActiveEditor.Account -> AccountEditSheet(
            existing = editor.existing,
            today = today,
            repository = repository,
            onDismiss = { activeEditor = null },
        )
        is ActiveEditor.Pocket -> PocketEditSheet(
            existing = editor.existing,
            activeAccounts = activeAccounts,
            today = today,
            repository = repository,
            onDismiss = { activeEditor = null },
        )
        is ActiveEditor.BudgetItem -> BudgetItemEditSheet(
            existing = editor.existing,
            repository = repository,
            onDismiss = { activeEditor = null },
        )
        is ActiveEditor.Debt -> DebtEditSheet(
            existing = editor.existing,
            today = today,
            repository = repository,
            onDismiss = { activeEditor = null },
        )
        is ActiveEditor.Household -> HouseholdMemberEditSheet(
            existing = editor.existing,
            repository = repository,
            onDismiss = { activeEditor = null },
        )
        null -> Unit
    }
}
