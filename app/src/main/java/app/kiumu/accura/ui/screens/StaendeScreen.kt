package app.kiumu.accura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.kiumu.accura.R
import app.kiumu.accura.data.AccountStandEntry
import app.kiumu.accura.data.DebtStandEntry
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.FinanceRepository
import app.kiumu.accura.data.RecordStandsRequest
import app.kiumu.accura.data.kern.Freshness
import app.kiumu.accura.data.model.EditableAccount
import app.kiumu.accura.data.model.EditableDebt
import app.kiumu.accura.data.model.EditablePocket
import app.kiumu.accura.data.model.EditableRecords
import app.kiumu.accura.ui.format.BetragEingabe
import app.kiumu.accura.ui.format.formatCents
import app.kiumu.accura.ui.format.formatDay
import app.kiumu.accura.ui.format.parseBetrag
import app.kiumu.accura.ui.katalog.Abschnitt
import app.kiumu.accura.ui.katalog.Ansicht
import app.kiumu.accura.ui.katalog.Betragsfeld
import app.kiumu.accura.ui.katalog.DatenalterChip
import app.kiumu.accura.ui.katalog.GespeichertZeichen
import app.kiumu.accura.ui.katalog.GruppenZeileInnen
import app.kiumu.accura.ui.katalog.HinweisKarte
import app.kiumu.accura.ui.katalog.Kachel
import app.kiumu.accura.ui.katalog.Kopfzeile
import app.kiumu.accura.ui.katalog.Leerzustand
import app.kiumu.accura.ui.katalog.ListenZeile
import app.kiumu.accura.ui.katalog.Listengruppe
import app.kiumu.accura.ui.katalog.PillenKnopf
import app.kiumu.accura.ui.katalog.Schrittanzeige
import app.kiumu.accura.ui.katalog.Tone
import app.kiumu.accura.ui.theme.Raster
import java.time.LocalDate
import kotlinx.coroutines.launch

private sealed interface StandItem {
    val id: String
    val name: String

    data class AccountItem(val account: EditableAccount) : StandItem {
        override val id: String get() = "acc:${account.id}"
        override val name: String get() = account.name
    }

    data class PocketItem(val pocket: EditablePocket, val parentName: String) : StandItem {
        override val id: String get() = "pocket:${pocket.id}"
        override val name: String get() = pocket.name
    }

    data class DebtItem(val debt: EditableDebt) : StandItem {
        override val id: String get() = "debt:${debt.id}"
        override val name: String get() = debt.lender
    }
}

private sealed interface StandDecision {
    data object Skipped : StandDecision
    data object Unchanged : StandDecision
    data class Changed(val cents: Long, val payoffQuoteCents: Long? = null) : StandDecision
}

private val standDecisionsSaver = listSaver<SnapshotStateMap<String, StandDecision>, String>(
    save = { map ->
        map.entries.map { (key, value) ->
            when (value) {
                StandDecision.Skipped -> "S|$key"
                StandDecision.Unchanged -> "U|$key"
                is StandDecision.Changed -> "C|${value.cents}|${value.payoffQuoteCents?.toString().orEmpty()}|$key"
            }
        }
    },
    restore = { list ->
        mutableStateMapOf<String, StandDecision>().apply {
            list.forEach { encoded ->
                when {
                    encoded.startsWith("S|") -> put(encoded.drop(2), StandDecision.Skipped)
                    encoded.startsWith("U|") -> put(encoded.drop(2), StandDecision.Unchanged)
                    encoded.startsWith("C|") -> {
                        val parts = encoded.split('|', limit = 4)
                        if (parts.size == 4) {
                            val cents = parts[1].toLongOrNull()
                            val payoff = parts[2].takeIf { it.isNotEmpty() }?.toLongOrNull()
                            if (cents != null) put(parts[3], StandDecision.Changed(cents, payoff))
                        }
                    }
                }
            }
        }
    },
)

/**
 * Geführter „Stände aktualisieren“-Flow:
 * Aktualisiert alle aktiven Konten, Pockets und (optional) Kredit-Bankstände
 * mit heutigem Datum atomar (ganz oder gar nicht).
 */
@Composable
fun StaendeScreen(
    records: EditableRecords,
    today: LocalDate,
    repository: FinanceRepository,
    onStartOnboarding: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeAccounts = remember(records.accounts) { records.accounts.filter { it.active } }
    val activePockets = remember(records.pockets) { records.pockets.filter { it.active } }
    val activeDebts = remember(records.debts) { records.debts.filter { it.active } }
    val accountNames = remember(records.accounts) { records.accounts.associate { it.id to it.name } }

    val allItems = remember(activeAccounts, activePockets, activeDebts) {
        buildList {
            activeAccounts.forEach { add(StandItem.AccountItem(it)) }
            activePockets.forEach { add(StandItem.PocketItem(it, accountNames[it.accountId] ?: "")) }
            activeDebts.forEach { add(StandItem.DebtItem(it)) }
        }
    }

    if (allItems.isEmpty()) {
        Ansicht(banner = {}, modifier = modifier) {
            Kopfzeile(titel = stringResource(R.string.stands_title), untertitel = null)
            Leerzustand(
                title = stringResource(R.string.stands_empty_title),
                text = stringResource(R.string.stands_empty_text),
                aktion = stringResource(R.string.setup_start),
                onAktion = onStartOnboarding,
            )
        }
        return
    }

    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    var savedCount by rememberSaveable { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val decisions = rememberSaveable(saver = standDecisionsSaver) { mutableStateMapOf<String, StandDecision>() }
    val saveErrorText = stringResource(R.string.error_save_failed)
    val scope = rememberCoroutineScope()

    val saved = savedCount
    if (saved != null) {
        Ansicht(banner = {}, modifier = modifier) {
            Kopfzeile(
                titel = stringResource(R.string.stands_done_title, saved),
                untertitel = stringResource(R.string.stands_done_text),
            )
            Kachel(modifier = Modifier.fillMaxWidth(), tone = Tone.Free, betont = true, innen = Raster.Hauptkarte) {
                GespeichertZeichen(gespeichert = true)
            }
            PillenKnopf(
                text = stringResource(R.string.stands_back_to_overview),
                onClick = onDone,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        return
    }

    val totalSteps = allItems.size + 1 // +1 für Zusammenfassung & atomares Speichern
    val currentStep = stepIndex.coerceIn(0, allItems.size)

    Ansicht(banner = {}, modifier = modifier) {
        if (currentStep < allItems.size) {
            val item = allItems[currentStep]
            Schrittanzeige(
                nummer = currentStep + 1,
                gesamt = totalSteps,
                thema = item.name,
                onZurueck = if (currentStep > 0) { { stepIndex = currentStep - 1; error = null } } else null,
                onSpaeter = onDone,
            )
            if (error != null) HinweisKarte(title = stringResource(R.string.error_title), text = error.orEmpty())

            when (item) {
                is StandItem.AccountItem -> AccountOrPocketStandStep(
                    key = item.id,
                    subtitle = stringResource(R.string.stands_type_account),
                    previousDay = item.account.stand?.day,
                    previousCents = item.account.stand?.balanceCents,
                    today = today,
                    onSkip = {
                        decisions[item.id] = StandDecision.Skipped
                        stepIndex = currentStep + 1
                    },
                    onUnchanged = item.account.stand?.let {
                        {
                            decisions[item.id] = StandDecision.Unchanged
                            stepIndex = currentStep + 1
                        }
                    },
                    onNext = { cents ->
                        decisions[item.id] = StandDecision.Changed(cents)
                        stepIndex = currentStep + 1
                    },
                )
                is StandItem.PocketItem -> AccountOrPocketStandStep(
                    key = item.id,
                    subtitle = stringResource(R.string.stands_type_pocket, item.parentName),
                    previousDay = item.pocket.stand?.day,
                    previousCents = item.pocket.stand?.balanceCents,
                    today = today,
                    onSkip = {
                        decisions[item.id] = StandDecision.Skipped
                        stepIndex = currentStep + 1
                    },
                    onUnchanged = item.pocket.stand?.let {
                        {
                            decisions[item.id] = StandDecision.Unchanged
                            stepIndex = currentStep + 1
                        }
                    },
                    onNext = { cents ->
                        decisions[item.id] = StandDecision.Changed(cents)
                        stepIndex = currentStep + 1
                    },
                )
                is StandItem.DebtItem -> DebtStandStep(
                    item = item.debt,
                    today = today,
                    onSkip = {
                        decisions[item.id] = StandDecision.Skipped
                        stepIndex = currentStep + 1
                    },
                    onNext = { cents, payoff ->
                        decisions[item.id] = StandDecision.Changed(cents, payoff)
                        stepIndex = currentStep + 1
                    },
                )
            }
        } else {
            Schrittanzeige(
                nummer = totalSteps,
                gesamt = totalSteps,
                thema = stringResource(R.string.stands_summary_title),
                onZurueck = { stepIndex = allItems.lastIndex; error = null },
                onSpaeter = onDone,
            )
            Text(stringResource(R.string.stands_summary_subtitle), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
            if (error != null) HinweisKarte(title = stringResource(R.string.error_title), text = error.orEmpty())

            Listengruppe {
                allItems.forEach { item ->
                    val decision = decisions[item.id] ?: StandDecision.Skipped
                    zeile {
                        val statusText = when (decision) {
                            StandDecision.Skipped -> stringResource(R.string.stands_status_skipped)
                            StandDecision.Unchanged -> {
                                val prev = when (item) {
                                    is StandItem.AccountItem -> item.account.stand?.balanceCents ?: 0L
                                    is StandItem.PocketItem -> item.pocket.stand?.balanceCents ?: 0L
                                    is StandItem.DebtItem -> item.debt.stand?.balanceCents ?: 0L
                                }
                                stringResource(R.string.stands_status_unchanged, formatCents(prev))
                            }
                            is StandDecision.Changed -> stringResource(R.string.stands_status_changed, formatCents(decision.cents))
                        }
                        ListenZeile(
                            title = item.name,
                            supporting = statusText,
                            innen = GruppenZeileInnen,
                            onClick = { stepIndex = allItems.indexOf(item) },
                            onClickLabel = stringResource(R.string.action_edit),
                        )
                    }
                }
            }

            val hasUpdates = allItems.any { (decisions[it.id] ?: StandDecision.Skipped) != StandDecision.Skipped }
            PillenKnopf(
                text = stringResource(R.string.stands_save_all),
                onClick = {
                    if (busy || !hasUpdates) return@PillenKnopf
                    busy = true
                    error = null
                    scope.launch {
                        val accountEntries = activeAccounts.mapNotNull { acc ->
                            when (val d = decisions["acc:${acc.id}"]) {
                                StandDecision.Unchanged -> AccountStandEntry(acc.id, unchanged = true, expected = acc.stand)
                                is StandDecision.Changed -> AccountStandEntry(acc.id, balanceCents = d.cents, expected = acc.stand)
                                else -> null
                            }
                        }
                        val pocketEntries = activePockets.mapNotNull { pocket ->
                            when (val d = decisions["pocket:${pocket.id}"]) {
                                StandDecision.Unchanged -> AccountStandEntry(pocket.id, unchanged = true, expected = pocket.stand)
                                is StandDecision.Changed -> AccountStandEntry(pocket.id, balanceCents = d.cents, expected = pocket.stand)
                                else -> null
                            }
                        }
                        val debtEntries = activeDebts.mapNotNull { debt ->
                            when (val d = decisions["debt:${debt.id}"]) {
                                is StandDecision.Changed -> DebtStandEntry(
                                    id = debt.id,
                                    balanceCents = d.cents,
                                    payoffQuoteCents = d.payoffQuoteCents,
                                    expected = debt.stand,
                                )
                                else -> null
                            }
                        }
                        val res = repository.recordStands(
                            RecordStandsRequest(
                                day = today,
                                accounts = accountEntries,
                                pockets = pocketEntries,
                                debts = debtEntries,
                            ),
                        )
                        busy = false
                        when (res) {
                            is EditResult.Success -> savedCount = res.value.count
                            is EditResult.Failure -> error = res.message ?: saveErrorText
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AccountOrPocketStandStep(
    key: String,
    subtitle: String,
    previousDay: LocalDate?,
    previousCents: Long?,
    today: LocalDate,
    onSkip: () -> Unit,
    onUnchanged: (() -> Unit)?,
    onNext: (Long) -> Unit,
) {
    var text by rememberSaveable(key) { mutableStateOf(previousCents?.let(::centsToInputText).orEmpty()) }
    var minus by rememberSaveable(key) { mutableStateOf((previousCents ?: 0L) < 0L) }
    val parsed = parseBetrag(text, minus)

    Kachel(modifier = Modifier.fillMaxWidth()) {
        Text(subtitle, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        if (previousDay != null) {
            DatenalterChip(
                day = previousDay,
                ageDays = Freshness.ageInDays(previousDay, today),
                stale = Freshness.isStale(previousDay, today, Freshness.BALANCE_STALE_AFTER_DAYS),
                today = today,
            )
        }
        Betragsfeld(
            label = stringResource(R.string.stands_field_balance),
            text = text,
            onTextChange = { text = it },
            minus = minus,
            onMinusChange = { minus = it },
            hint = stringResource(R.string.stands_hint_today, formatDay(today, today)),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng)) {
        if (onUnchanged != null) {
            OutlinedButton(
                onClick = onUnchanged,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.stands_unchanged)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Raster.Eng), modifier = Modifier.fillMaxWidth()) {
            TextButton(
                onClick = onSkip,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_skip)) }
            Button(
                onClick = { (parsed as? BetragEingabe.Gueltig)?.let { onNext(it.cents) } },
                enabled = parsed is BetragEingabe.Gueltig,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_next)) }
        }
    }
}

@Composable
private fun DebtStandStep(
    item: EditableDebt,
    today: LocalDate,
    onSkip: () -> Unit,
    onNext: (balanceCents: Long, payoffQuoteCents: Long?) -> Unit,
) {
    var balanceText by rememberSaveable("debt:${item.id}") {
        mutableStateOf(item.stand?.balanceCents?.let(::centsToInputText).orEmpty())
    }
    var payoffText by rememberSaveable("debtPayoff:${item.id}") {
        mutableStateOf(item.stand?.payoffQuoteCents?.let(::centsToInputText).orEmpty())
    }
    val parsedBalance = parseBetrag(balanceText)
    val parsedPayoff = parseBetrag(payoffText)

    Kachel(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.stands_type_debt), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        item.stand?.let { stand ->
            DatenalterChip(
                day = stand.day,
                ageDays = Freshness.ageInDays(stand.day, today),
                stale = Freshness.isStale(stand.day, today, Freshness.DEBT_ANCHOR_STALE_AFTER_DAYS),
                today = today,
            )
        }
        Betragsfeld(
            label = stringResource(R.string.stands_field_debt_balance),
            text = balanceText,
            onTextChange = { balanceText = it },
            hint = stringResource(R.string.stands_hint_debt),
        )
        Betragsfeld(
            label = stringResource(R.string.stands_field_payoff_quote),
            text = payoffText,
            onTextChange = { payoffText = it },
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(Raster.Eng), modifier = Modifier.fillMaxWidth()) {
        TextButton(
            onClick = onSkip,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.action_skip)) }
        Button(
            onClick = {
                val cents = (parsedBalance as? BetragEingabe.Gueltig)?.cents ?: return@Button
                onNext(cents, (parsedPayoff as? BetragEingabe.Gueltig)?.cents)
            },
            enabled = parsedBalance is BetragEingabe.Gueltig && parsedBalance.cents >= 0L && parsedPayoff !is BetragEingabe.Ungueltig,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.action_next)) }
    }
}
