package app.kiumu.accura.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.kiumu.accura.R
import app.kiumu.accura.data.ViewState
import app.kiumu.accura.data.model.CategoryBudgetComparison
import app.kiumu.accura.data.model.CategoryMonthlyDelta
import app.kiumu.accura.data.model.MonthlyComparison
import app.kiumu.accura.data.model.SpendingModel
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionSource
import app.kiumu.accura.data.model.TransactionView
import app.kiumu.accura.ui.format.formatCents
import app.kiumu.accura.ui.format.formatDay
import app.kiumu.accura.ui.format.formatMonth
import app.kiumu.accura.ui.format.formatPercent
import app.kiumu.accura.ui.format.formatSignedCents
import app.kiumu.accura.ui.format.formatSignedPercent
import app.kiumu.accura.ui.katalog.Abschnitt
import app.kiumu.accura.ui.katalog.AddIcon
import app.kiumu.accura.ui.katalog.Ansicht
import app.kiumu.accura.ui.katalog.BalkenZeile
import app.kiumu.accura.ui.katalog.Betrag
import app.kiumu.accura.ui.katalog.DocumentIcon
import app.kiumu.accura.ui.katalog.GruppenZeileInnen
import app.kiumu.accura.ui.katalog.IconScheibe
import app.kiumu.accura.ui.katalog.Kachel
import app.kiumu.accura.ui.katalog.KachelRaster
import app.kiumu.accura.ui.katalog.Kopfzeile
import app.kiumu.accura.ui.katalog.Leerzustand
import app.kiumu.accura.ui.katalog.ListenZeile
import app.kiumu.accura.ui.katalog.Listengruppe
import app.kiumu.accura.ui.katalog.Marke
import app.kiumu.accura.ui.katalog.PillenKnopf
import app.kiumu.accura.ui.katalog.ReceiptIcon
import app.kiumu.accura.ui.katalog.RollenPunkt
import app.kiumu.accura.ui.katalog.StackedFontScale
import app.kiumu.accura.ui.katalog.Tone
import app.kiumu.accura.ui.katalog.TrendingUpIcon
import app.kiumu.accura.ui.katalog.Verlaufskurve
import app.kiumu.accura.ui.katalog.ViewStateHost
import app.kiumu.accura.ui.katalog.aufklappen
import app.kiumu.accura.ui.katalog.colors
import app.kiumu.accura.ui.katalog.kachelZusatz
import app.kiumu.accura.ui.katalog.zuklappen
import app.kiumu.accura.ui.theme.Raster
import java.time.YearMonth

/**
 * Tägliche Ausgaben & Eingänge: Entwurfs-Posteingang (Revolut-Mitleser), Monats- & Kategorie-Auswertung
 * inkl. Budget-vs.-Ist, Monatsverlauf und Buchungsliste mit schneller manueller Erfassung.
 */
@Composable
fun AusgabenScreen(
    state: ViewState<SpendingModel>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectMonth: (YearMonth) -> Unit = {},
    onAddTransaction: (() -> Unit)? = null,
    onEditTransaction: ((TransactionView) -> Unit)? = null,
    onConfirmDraft: ((transactionId: String, category: String, rememberRule: Boolean) -> Unit)? = null,
    onDismissDraft: ((TransactionView) -> Unit)? = null,
    onRestoreTransaction: ((TransactionView) -> Unit)? = null,
    onOpenRevolutSettings: (() -> Unit)? = null,
    onImportCsv: (() -> Unit)? = null,
) {
    ViewStateHost(
        state = state,
        onRetry = onRetry,
        modifier = modifier,
        empty = {
            Column(verticalArrangement = Arrangement.spacedBy(Raster.Luecke)) {
                Leerzustand(
                    title = stringResource(R.string.spending_empty_title),
                    text = stringResource(R.string.spending_empty_text),
                    aktion = if (onAddTransaction != null) stringResource(R.string.spending_add_button) else null,
                    onAktion = onAddTransaction ?: {},
                )
                if (onImportCsv != null) {
                    OutlinedButton(
                        onClick = onImportCsv,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(DocumentIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.csv_import_button))
                    }
                }
                if (onOpenRevolutSettings != null) {
                    OutlinedButton(
                        onClick = onOpenRevolutSettings,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.spending_open_revolut_settings)) }
                }
            }
        },
    ) { model, banner ->
        AusgabenContent(
            model = model,
            banner = banner,
            onSelectMonth = onSelectMonth,
            onAddTransaction = onAddTransaction,
            onEditTransaction = onEditTransaction,
            onConfirmDraft = onConfirmDraft,
            onDismissDraft = onDismissDraft,
            onRestoreTransaction = onRestoreTransaction,
            onImportCsv = onImportCsv,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AusgabenContent(
    model: SpendingModel,
    banner: @Composable () -> Unit,
    onSelectMonth: (YearMonth) -> Unit,
    onAddTransaction: (() -> Unit)?,
    onEditTransaction: ((TransactionView) -> Unit)?,
    onConfirmDraft: ((String, String, Boolean) -> Unit)?,
    onDismissDraft: ((TransactionView) -> Unit)?,
    onRestoreTransaction: ((TransactionView) -> Unit)?,
    onImportCsv: (() -> Unit)?,
) {
    val monthText = formatMonth(model.selectedMonth)
    val countText = pluralStringResource(R.plurals.transactions_count, model.transactions.size, model.transactions.size)
    var categoryFilter by rememberSaveable(model.selectedMonth.toString()) { mutableStateOf<String?>(null) }

    Ansicht(banner = banner) {
        Kopfzeile(
            titel = stringResource(R.string.spending_title),
            untertitel = stringResource(R.string.spending_subtitle, monthText, countText),
        )

        if (model.drafts.isNotEmpty()) {
            Abschnitt(
                title = stringResource(R.string.spending_drafts_section, model.draftCount),
                untertitel = stringResource(R.string.spending_drafts_subtitle),
            )
            model.drafts.forEach { draft ->
                DraftCard(
                    draft = draft,
                    model = model,
                    onConfirm = onConfirmDraft,
                    onDismiss = onDismissDraft,
                    onEdit = onEditTransaction,
                )
            }
        }

        if (onAddTransaction != null) {
            PillenKnopf(
                text = stringResource(R.string.spending_add_button),
                onClick = onAddTransaction,
                icon = AddIcon,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (onImportCsv != null) {
            OutlinedButton(
                onClick = onImportCsv,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(DocumentIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.csv_import_button))
            }
        }

        if (model.availableMonths.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                model.availableMonths.forEach { month ->
                    FilterChip(
                        selected = month == model.selectedMonth,
                        onClick = { onSelectMonth(month) },
                        label = { Text(formatMonth(month)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }

        KachelRaster(
            listOf(
                { mod ->
                    Kachel(
                        modifier = mod.semantics(mergeDescendants = true) { },
                        tone = Tone.Neutral,
                        betont = true,
                    ) {
                        Text(stringResource(R.string.spending_month_expenses), style = MaterialTheme.typography.titleSmall)
                        Betrag(model.confirmedExpensesCents, style = MaterialTheme.typography.headlineSmall, autoShrink = true)
                        Text(
                            stringResource(R.string.spending_month_expenses_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = Tone.Neutral.kachelZusatz(betont = true),
                        )
                    }
                },
                { mod ->
                    Kachel(
                        modifier = mod.semantics(mergeDescendants = true) { },
                        tone = Tone.Free,
                        betont = false,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Raster.Eng),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RollenPunkt(Tone.Free)
                            Text(stringResource(R.string.spending_month_income), style = MaterialTheme.typography.titleSmall)
                        }
                        Betrag(model.confirmedIncomeCents, style = MaterialTheme.typography.headlineSmall, autoShrink = true)
                        Text(
                            stringResource(R.string.spending_month_income_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = Tone.Free.kachelZusatz(betont = false),
                        )
                    }
                },
            ),
        )

        if (model.budgetComparisons.isNotEmpty()) {
            Abschnitt(
                title = stringResource(R.string.spending_budget_vs_actual_section),
                untertitel = stringResource(R.string.spending_budget_vs_actual_subtitle),
            )
            model.budgetComparisons.forEach { comparison ->
                BudgetComparisonCard(comparison)
            }
        }

        model.monthlyComparison?.let { comparison ->
            MonthlyComparisonSection(
                comparison = comparison,
                selectedMonth = model.selectedMonth,
                currentExpensesCents = model.confirmedExpensesCents,
                currentIncomeCents = model.confirmedIncomeCents,
            )
        }

        if (model.categories.isNotEmpty()) {
            Abschnitt(
                title = stringResource(R.string.spending_categories_section),
                untertitel = stringResource(R.string.spending_categories_subtitle),
            )
            val max = model.categories.maxOfOrNull { it.spentCents }?.coerceAtLeast(1L) ?: 1L
            val primary = MaterialTheme.colorScheme.primary
            Kachel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(Raster.Luecke)) {
                    model.categories.forEach { category ->
                        BalkenZeile(
                            name = category.category,
                            cents = category.spentCents,
                            anteil = category.spentCents.toFloat() / max,
                            farbe = primary,
                            zusatz = stringResource(R.string.spending_category_share, formatPercent(category.sharePercent)),
                        )
                    }
                }
            }
        }

        if (model.dailySeries.isNotEmpty() && model.confirmedExpensesCents > 0L) {
            Abschnitt(
                title = stringResource(R.string.spending_trend_section),
                untertitel = stringResource(R.string.spending_trend_subtitle),
            )
            MonthlyTrendCard(model)
        }

        Abschnitt(stringResource(R.string.spending_transactions_section))
        val availableCategories = remember(model.transactions) {
            model.transactions.map { it.category }.distinct()
        }
        if (availableCategories.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = categoryFilter == null,
                    onClick = { categoryFilter = null },
                    label = { Text(stringResource(R.string.spending_filter_all)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                availableCategories.forEach { cat ->
                    FilterChip(
                        selected = categoryFilter == cat,
                        onClick = { categoryFilter = cat },
                        label = { Text(cat) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }

        val visibleTransactions = remember(model.transactions, categoryFilter) {
            val f = categoryFilter
            if (f == null) model.transactions else model.transactions.filter { it.category == f }
        }
        if (visibleTransactions.isEmpty()) {
            Kachel(modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.spending_no_transactions_month),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Listengruppe {
                visibleTransactions.forEach { tx ->
                    zeile {
                        val isIncome = tx.direction == TransactionDirection.INCOME
                        val sourceLabel = stringResource(tx.source.labelRes())
                        val dayText = formatDay(tx.day, model.today)
                        ListenZeile(
                            title = tx.merchant,
                            supporting = listOf(tx.category, dayText, sourceLabel).joinToString(" · "),
                            amountCents = if (isIncome) tx.amountCents else -tx.amountCents,
                            leading = {
                                IconScheibe(
                                    icon = if (isIncome) TrendingUpIcon else ReceiptIcon,
                                    tone = if (isIncome) Tone.Free else Tone.Neutral,
                                )
                            },
                            onClick = onEditTransaction?.let { cb -> { cb(tx) } },
                            onClickLabel = if (onEditTransaction != null) stringResource(R.string.action_edit) else null,
                            innen = GruppenZeileInnen,
                            betragStil = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }

        if (model.dismissedTransactions.isNotEmpty() && onRestoreTransaction != null) {
            var showDismissed by rememberSaveable { mutableStateOf(false) }
            val stateText = stringResource(if (showDismissed) R.string.state_expanded else R.string.state_collapsed)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { showDismissed = !showDismissed }
                    .semantics { stateDescription = stateText },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.spending_dismissed_section, model.dismissedTransactions.size),
                    style = MaterialTheme.typography.titleSmall,
                )
                Icon(if (showDismissed) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
            }
            AnimatedVisibility(visible = showDismissed, enter = aufklappen(), exit = zuklappen()) {
                Listengruppe {
                    model.dismissedTransactions.forEach { tx ->
                        zeile {
                            val isIncome = tx.direction == TransactionDirection.INCOME
                            ListenZeile(
                                title = tx.merchant,
                                supporting = listOf(tx.category, formatDay(tx.day, model.today)).joinToString(" · "),
                                amountCents = if (isIncome) tx.amountCents else -tx.amountCents,
                                trailing = { Marke(stringResource(R.string.spending_action_restore)) },
                                onClick = { onRestoreTransaction(tx) },
                                onClickLabel = stringResource(R.string.spending_action_restore),
                                innen = GruppenZeileInnen,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DraftCard(
    draft: TransactionView,
    model: SpendingModel,
    onConfirm: ((String, String, Boolean) -> Unit)?,
    onDismiss: ((TransactionView) -> Unit)?,
    onEdit: ((TransactionView) -> Unit)?,
) {
    val isIncome = draft.direction == TransactionDirection.INCOME
    val categories = standardSpendingCategories()
    var selectedCategory by rememberSaveable(draft.id) { mutableStateOf(draft.category) }
    var rememberRule by rememberSaveable(draft.id) { mutableStateOf(true) }
    val stacked = LocalDensity.current.fontScale >= StackedFontScale

    Kachel(
        modifier = Modifier.fillMaxWidth(),
        tone = if (isIncome) Tone.Free else Tone.Reserve,
        betont = false,
    ) {
        val headerClick = if (onEdit != null) {
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.action_edit)) { onEdit(draft) }
        } else {
            Modifier.fillMaxWidth()
        }
        val amountText = if (isIncome) formatSignedCents(draft.amountCents) else formatCents(draft.amountCents)
        if (stacked) {
            Column(modifier = headerClick, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(draft.merchant, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                BetragText(
                    text = amountText,
                    style = MaterialTheme.typography.titleLarge,
                    autoShrink = true,
                )
            }
        } else {
            Row(
                modifier = headerClick,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    draft.merchant,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                BetragText(
                    text = amountText,
                    style = MaterialTheme.typography.titleLarge,
                    autoShrink = false,
                )
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Marke(stringResource(draft.source.labelRes()))
            Marke(stringResource(if (isIncome) R.string.spending_direction_income else R.string.spending_direction_expense))
            Marke(formatDay(draft.day, model.today))
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory.equals(cat, ignoreCase = true),
                    onClick = { selectedCategory = cat },
                    label = { Text(cat) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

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

        if (onConfirm != null || onDismiss != null) {
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng), modifier = Modifier.fillMaxWidth()) {
                    if (onConfirm != null) {
                        Button(
                            onClick = { onConfirm(draft.id, selectedCategory, rememberRule) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.spending_draft_confirm)) }
                    }
                    if (onDismiss != null) {
                        OutlinedButton(
                            onClick = { onDismiss(draft) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.spending_draft_dismiss)) }
                    }
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Raster.Eng),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (onDismiss != null) {
                        OutlinedButton(
                            onClick = { onDismiss(draft) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.spending_draft_dismiss)) }
                    }
                    if (onConfirm != null) {
                        Button(
                            onClick = { onConfirm(draft.id, selectedCategory, rememberRule) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.spending_draft_confirm)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetComparisonCard(comparison: CategoryBudgetComparison) {
    val tone = if (comparison.overBudget) Tone.Attention else Tone.Free
    val colors = tone.colors()
    val betont = comparison.isGroceries
    val zusatz = tone.kachelZusatz(betont)
    val barFill = (comparison.usageBps.coerceIn(0, 10_000) / 10_000f)
    val stacked = LocalDensity.current.fontScale >= StackedFontScale

    val titleText = if (comparison.isGroceries) {
        stringResource(R.string.spending_budget_groceries_badge)
    } else {
        comparison.category
    }
    Kachel(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
        tone = tone,
        betont = betont,
    ) {
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(titleText, style = MaterialTheme.typography.titleSmall)
                BetragText(formatCents(comparison.spentCents), style = MaterialTheme.typography.titleMedium, autoShrink = true)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!betont) RollenPunkt(tone)
                    Text(titleText, style = MaterialTheme.typography.titleSmall)
                }
                BetragText(formatCents(comparison.spentCents), style = MaterialTheme.typography.titleMedium)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(barFill)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(colors.accent),
            )
        }

        val statusText = if (comparison.overBudget) {
            stringResource(
                R.string.spending_budget_over,
                formatCents(comparison.spentCents),
                formatCents(comparison.budgetCents),
                formatPercent(comparison.usagePercent),
                formatCents(-comparison.remainingCents),
            )
        } else {
            stringResource(
                R.string.spending_budget_within,
                formatCents(comparison.spentCents),
                formatCents(comparison.budgetCents),
                formatPercent(comparison.usagePercent),
                formatCents(comparison.remainingCents),
            )
        }
        Text(statusText, style = MaterialTheme.typography.bodySmall, color = zusatz)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyComparisonSection(
    comparison: MonthlyComparison,
    selectedMonth: YearMonth,
    currentExpensesCents: Long,
    currentIncomeCents: Long,
) {
    val defaultUseAvg = !comparison.hasPreviousMonthData
    var useThreeMonthAvg by rememberSaveable(selectedMonth.toString()) { mutableStateOf(defaultUseAvg) }
    val showAvg = if (!comparison.hasPreviousMonthData) {
        true
    } else if (comparison.threeMonthSampleCount == 0) {
        false
    } else {
        useThreeMonthAvg
    }

    Abschnitt(
        title = stringResource(R.string.comparison_section_title),
        untertitel = stringResource(R.string.comparison_section_subtitle),
    )

    if (comparison.hasPreviousMonthData && comparison.threeMonthSampleCount > 0) {
        val avgLabel = if (comparison.threeMonthSampleCount >= 3) {
            stringResource(R.string.comparison_mode_avg_3)
        } else {
            stringResource(R.string.comparison_mode_avg_n, comparison.threeMonthSampleCount)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilterChip(
                selected = !showAvg,
                onClick = { useThreeMonthAvg = false },
                label = { Text(stringResource(R.string.comparison_mode_prev, formatMonth(comparison.previousMonth))) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
                selected = showAvg,
                onClick = { useThreeMonthAvg = true },
                label = { Text(avgLabel) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    val expBase = if (showAvg) comparison.threeMonthAvgExpensesCents else comparison.previousExpensesCents
    val expDelta = if (showAvg) comparison.expensesDeltaVsThreeMonthAvgCents else comparison.expensesDeltaVsPreviousCents
    val expPct = if (showAvg) comparison.expensesDeltaVsThreeMonthAvgPercent else comparison.expensesDeltaVsPreviousPercent

    val incBase = if (showAvg) comparison.threeMonthAvgIncomeCents else comparison.previousIncomeCents
    val incDelta = if (showAvg) comparison.incomeDeltaVsThreeMonthAvgCents else comparison.incomeDeltaVsPreviousCents
    val incPct = if (showAvg) comparison.incomeDeltaVsThreeMonthAvgPercent else comparison.incomeDeltaVsPreviousPercent

    val expTone = when {
        expDelta == null || expDelta == 0L -> Tone.Neutral
        expDelta > 0L -> Tone.Attention
        else -> Tone.Free
    }
    Kachel(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, tone = expTone, betont = false) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Raster.Eng),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RollenPunkt(expTone)
            Text(stringResource(R.string.comparison_expenses_label), style = MaterialTheme.typography.titleSmall)
        }
        if (expDelta != null) {
            Text(
                text = formatComparisonDeltaText(expDelta, expPct),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (expBase != null) {
            Text(
                text = stringResource(
                    if (showAvg) R.string.comparison_baseline_avg else R.string.comparison_baseline_prev,
                    formatCents(expBase),
                ) + " · " + stringResource(R.string.comparison_current_vs_base, formatCents(currentExpensesCents), formatCents(expBase)).substringBefore(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (incBase != null && (currentIncomeCents > 0L || incBase > 0L) && incDelta != null) {
            Column(
                modifier = Modifier.padding(top = Raster.Eng),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(stringResource(R.string.comparison_income_label), style = MaterialTheme.typography.labelLarge)
                Text(
                    text = formatComparisonDeltaText(incDelta, incPct),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(
                        if (showAvg) R.string.comparison_baseline_avg else R.string.comparison_baseline_prev,
                        formatCents(incBase),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    val topCategories = comparison.categories.take(5)
    if (topCategories.isNotEmpty()) {
        Kachel(modifier = Modifier.fillMaxWidth(), tone = Tone.Neutral, betont = false) {
            Text(
                stringResource(R.string.comparison_categories_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            Column(verticalArrangement = Arrangement.spacedBy(Raster.Eng)) {
                topCategories.forEach { cat ->
                    CategoryDeltaRow(cat = cat, showAvg = showAvg)
                }
            }
        }
    }
}

@Composable
private fun CategoryDeltaRow(
    cat: CategoryMonthlyDelta,
    showAvg: Boolean,
) {
    val base = if (showAvg) cat.threeMonthAvgCents else cat.previousMonthCents
    val delta = if (showAvg) cat.deltaVsThreeMonthAvgCents else cat.deltaVsPreviousCents
    val pct = if (showAvg) cat.deltaVsThreeMonthAvgPercent else cat.deltaVsPreviousPercent
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    val title = cat.category
    val tone = when {
        delta == null || delta == 0L -> Tone.Neutral
        delta > 0L -> Tone.Attention
        else -> Tone.Free
    }
    val deltaText = delta?.let { formatComparisonDeltaText(it, pct) } ?: formatCents(cat.currentCents)
    val baseLine = base?.let {
        val raw = stringResource(R.string.comparison_current_vs_base, formatCents(cat.currentCents), formatCents(it))
        if (cat.isGroceries) stringResource(R.string.comparison_groceries_focus_prefix, raw) else raw
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (stacked) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Raster.Eng),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RollenPunkt(tone)
                Text(title, style = MaterialTheme.typography.titleSmall)
            }
            Text(deltaText, style = MaterialTheme.typography.bodyMedium)
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(Raster.Eng),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RollenPunkt(tone)
                    Text(title, style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    text = deltaText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
        if (baseLine != null) {
            Text(
                text = baseLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun formatComparisonDeltaText(deltaCents: Long, deltaPercent: Int?): String {
    val base = when {
        deltaCents > 0L -> stringResource(R.string.comparison_delta_more, formatCents(deltaCents))
        deltaCents < 0L -> stringResource(R.string.comparison_delta_less, formatCents(-deltaCents))
        else -> stringResource(R.string.comparison_delta_same)
    }
    return if (deltaPercent != null && deltaCents != 0L) {
        stringResource(R.string.comparison_delta_with_pct, base, formatSignedPercent(deltaPercent))
    } else {
        base
    }
}

@Composable
private fun MonthlyTrendCard(model: SpendingModel) {
    val firstDay = model.dailySeries.first().day
    val lastDay = model.dailySeries.last().day
    val description = stringResource(
        R.string.spending_trend_description,
        formatMonth(model.selectedMonth),
        formatDay(lastDay, model.today),
        formatCents(model.confirmedExpensesCents),
    )
    var showWeeks by rememberSaveable(model.selectedMonth.toString()) { mutableStateOf(false) }
    val stateText = stringResource(if (showWeeks) R.string.state_expanded else R.string.state_collapsed)

    Kachel(modifier = Modifier.fillMaxWidth()) {
        Verlaufskurve(
            werte = model.dailySeries.map { it.cumulativeExpensesCents },
            tone = Tone.Neutral,
            beschreibung = description,
            anfang = formatDay(firstDay, model.today),
            ende = formatDay(lastDay, model.today),
        )
        if (model.weeklyTotals.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.table_action)) { showWeeks = !showWeeks }
                    .semantics { stateDescription = stateText },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.table_toggle), style = MaterialTheme.typography.labelLarge)
                Icon(if (showWeeks) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
            }
            AnimatedVisibility(visible = showWeeks, enter = aufklappen(), exit = zuklappen()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                    model.weeklyTotals.forEach { week ->
                        ListenZeile(
                            title = stringResource(
                                R.string.spending_trend_week_label,
                                week.weekIndex,
                                formatDay(week.startDay, model.today),
                                formatDay(week.endDay, model.today),
                            ),
                            supporting = week.incomeCents.takeIf { it > 0L }?.let {
                                stringResource(R.string.spending_trend_week_income, formatCents(it))
                            },
                            amountCents = week.expensesCents,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BetragText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    autoShrink: Boolean = false,
) {
    if (autoShrink) {
        app.kiumu.accura.ui.katalog.BetragGross(text = text, style = style)
    } else {
        Text(
            text = text,
            style = style.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
            softWrap = false,
        )
    }
}

private fun TransactionSource.labelRes(): Int = when (this) {
    TransactionSource.MANUAL -> R.string.spending_source_manual
    TransactionSource.REVOLUT_PUSH -> R.string.spending_source_revolut
    TransactionSource.CSV -> R.string.spending_source_csv
}
