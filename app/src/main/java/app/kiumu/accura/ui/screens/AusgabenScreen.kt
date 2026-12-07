package app.kiumu.accura.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiumu.accura.R
import app.kiumu.accura.data.ViewState
import app.kiumu.accura.data.model.CategoryBudgetComparison
import app.kiumu.accura.data.model.CategoryMonthlyDelta
import app.kiumu.accura.data.model.MonthlyComparison
import app.kiumu.accura.data.model.SpendingCategoryShare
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
import app.kiumu.accura.ui.katalog.Betrag
import app.kiumu.accura.ui.katalog.Blatt
import app.kiumu.accura.ui.katalog.CategoryIcon
import app.kiumu.accura.ui.katalog.DashIcon
import app.kiumu.accura.ui.katalog.DiningIcon
import app.kiumu.accura.ui.katalog.DocumentIcon
import app.kiumu.accura.ui.katalog.GroceriesIcon
import app.kiumu.accura.ui.katalog.GruppenZeileInnen
import app.kiumu.accura.ui.katalog.HealthIcon
import app.kiumu.accura.ui.katalog.HeroBetrag
import app.kiumu.accura.ui.katalog.HomeIcon
import app.kiumu.accura.ui.katalog.IconScheibe
import app.kiumu.accura.ui.katalog.Kachel
import app.kiumu.accura.ui.katalog.Leerzustand
import app.kiumu.accura.ui.katalog.LeisureIcon
import app.kiumu.accura.ui.katalog.ListenZeile
import app.kiumu.accura.ui.katalog.Listengruppe
import app.kiumu.accura.ui.katalog.Marke
import app.kiumu.accura.ui.katalog.ReceiptIcon
import app.kiumu.accura.ui.katalog.SaeulenDiagramm
import app.kiumu.accura.ui.katalog.SaeulenPunkt
import app.kiumu.accura.ui.katalog.SegmentLeiste
import app.kiumu.accura.ui.katalog.SegmentTeil
import app.kiumu.accura.ui.katalog.StackedFontScale
import app.kiumu.accura.ui.katalog.SubscriptionsIcon
import app.kiumu.accura.ui.katalog.TonalAktionsPille
import app.kiumu.accura.ui.katalog.TonalIconKnopf
import app.kiumu.accura.ui.katalog.Tone
import app.kiumu.accura.ui.katalog.TransportIcon
import app.kiumu.accura.ui.katalog.TrendingDownIcon
import app.kiumu.accura.ui.katalog.TrendingUpIcon
import app.kiumu.accura.ui.katalog.ViewStateHost
import app.kiumu.accura.ui.katalog.aufklappen
import app.kiumu.accura.ui.katalog.colors
import app.kiumu.accura.ui.katalog.kachelText
import app.kiumu.accura.ui.katalog.tabular
import app.kiumu.accura.ui.katalog.zuklappen
import app.kiumu.accura.ui.theme.AccuraTheme
import app.kiumu.accura.ui.theme.Raster
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Tägliche Ausgaben & Eingänge im Google-Health- / M3-Expressive-System:
 * ruhige Kopfzeile + Monats-Pille, Ausgaben-Hero mit Vergleich und Balkengrafik ganz oben,
 * kompakter Entwurfs-Posteingang mit Kategorie-Bottom-Sheet, Lebensmittel-Budget-Fokus,
 * Kategorien-Aufschlüsselung mit Segment-Leiste und nach Tagen gruppierte Buchungsliste.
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
                if (onImportCsv != null || onOpenRevolutSettings != null) {
                    Listengruppe {
                        if (onImportCsv != null) {
                            zeile {
                                ListenZeile(
                                    title = stringResource(R.string.csv_import_button),
                                    leading = { IconScheibe(DocumentIcon, Tone.Neutral) },
                                    onClick = onImportCsv,
                                    innen = GruppenZeileInnen,
                                )
                            }
                        }
                        if (onOpenRevolutSettings != null) {
                            zeile {
                                ListenZeile(
                                    title = stringResource(R.string.spending_open_revolut_settings),
                                    leading = { IconScheibe(ReceiptIcon, Tone.Reserve) },
                                    onClick = onOpenRevolutSettings,
                                    innen = GruppenZeileInnen,
                                )
                            }
                        }
                    }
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
    val comparison = model.monthlyComparison
    val defaultUseAvg = comparison != null && !comparison.hasPreviousMonthData
    var useThreeMonthAvg by rememberSaveable(model.selectedMonth.toString()) { mutableStateOf(defaultUseAvg) }
    val showAvg = when {
        comparison == null -> false
        !comparison.hasPreviousMonthData -> true
        comparison.threeMonthSampleCount == 0 -> false
        else -> useThreeMonthAvg
    }
    var categoryFilter by rememberSaveable(model.selectedMonth.toString()) { mutableStateOf<String?>(null) }

    Ansicht(banner = banner) {
        AusgabenKopfzeile(
            transactionCount = model.transactions.size,
            onImportCsv = onImportCsv,
            onAddTransaction = onAddTransaction,
        )

        MonatsPille(
            selectedMonth = model.selectedMonth,
            availableMonths = model.availableMonths,
            onSelectMonth = onSelectMonth,
        )

        AusgabenHeroKarte(
            model = model,
            showAvg = showAvg,
            onToggleAvg = { useThreeMonthAvg = it },
        )

        if (model.drafts.isNotEmpty()) {
            EntwurfsPosteingang(
                model = model,
                onConfirm = onConfirmDraft,
                onDismiss = onDismissDraft,
                onEdit = onEditTransaction,
            )
        }

        val groceriesBudget = model.budgetComparisons.firstOrNull { it.isGroceries }
        val otherBudgets = remember(model.budgetComparisons) { model.budgetComparisons.filterNot { it.isGroceries } }
        val groceriesDelta = comparison?.categories?.firstOrNull { it.isGroceries }
        if (groceriesBudget != null) {
            LebensmittelFokusKarte(
                comparison = groceriesBudget,
                delta = groceriesDelta,
                showAvg = showAvg,
            )
        }
        if (otherBudgets.isNotEmpty()) {
            WeitereBudgetsBereich(otherBudgets)
        }

        if (model.categories.isNotEmpty()) {
            KategorienAufschluesselung(
                categories = model.categories,
                deltas = comparison?.categories.orEmpty(),
                showAvg = showAvg,
            )
        }

        BuchungenBereich(
            model = model,
            categoryFilter = categoryFilter,
            onSelectFilter = { categoryFilter = it },
            onEditTransaction = onEditTransaction,
            onRestoreTransaction = onRestoreTransaction,
        )
    }
}

/** Ruhige Kopfzeile mit Titel + Buchungszahl links und zwei harmonischen runden Tonal-Icon-Buttons rechts. */
@Composable
private fun AusgabenKopfzeile(
    transactionCount: Int,
    onImportCsv: (() -> Unit)?,
    onAddTransaction: (() -> Unit)?,
) {
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    val countText = pluralStringResource(R.plurals.transactions_count, transactionCount, transactionCount)

    val aktionen: @Composable () -> Unit = {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onImportCsv != null) {
                TonalIconKnopf(
                    icon = DocumentIcon,
                    beschreibung = stringResource(R.string.csv_import_button),
                    onClick = onImportCsv,
                )
            }
            if (onAddTransaction != null) {
                TonalIconKnopf(
                    icon = AddIcon,
                    beschreibung = stringResource(R.string.spending_add_button),
                    onClick = onAddTransaction,
                    flaeche = MaterialTheme.colorScheme.primaryContainer,
                    inhaltFarbe = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (stacked) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.spending_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = countText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (onImportCsv != null || onAddTransaction != null) {
                    aktionen()
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.spending_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                aktionen()
            }
        }
    }
}

/** Kompakte Monats-Pille (`‹ August 2026 ›`). */
@Composable
private fun MonatsPille(
    selectedMonth: YearMonth,
    availableMonths: List<YearMonth>,
    onSelectMonth: (YearMonth) -> Unit,
) {
    val index = availableMonths.indexOf(selectedMonth)
    val prevMonth = if (index in 0 until availableMonths.lastIndex) availableMonths[index + 1] else null
    val nextMonth = if (index > 0) availableMonths[index - 1] else null

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TonalIconKnopf(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                beschreibung = stringResource(R.string.spending_month_prev),
                onClick = { prevMonth?.let(onSelectMonth) },
                enabled = prevMonth != null,
                flaeche = Color.Transparent,
            )
            Text(
                text = formatMonth(selectedMonth),
                style = MaterialTheme.typography.titleSmall.tabular(),
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            TonalIconKnopf(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                beschreibung = stringResource(R.string.spending_month_next),
                onClick = { nextMonth?.let(onSelectMonth) },
                enabled = nextMonth != null,
                flaeche = Color.Transparent,
            )
        }
    }
}

/**
 * Premium-Hero-Karte „Ausgaben im Monat“: große Display-Zahl, ruhiger Vergleichs-Indikator mit
 * Symbol + Text, optionaler Eingänge-Indikator und Google-Health-Balkengrafik direkt darunter.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AusgabenHeroKarte(
    model: SpendingModel,
    showAvg: Boolean,
    onToggleAvg: (Boolean) -> Unit,
) {
    val comparison = model.monthlyComparison
    var showWeeks by rememberSaveable(model.selectedMonth.toString()) { mutableStateOf(false) }

    Kachel(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        innen = Raster.Hauptkarte,
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.spending_month_expenses),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (model.confirmedIncomeCents > 0L) {
                val freeColors = AccuraTheme.colors.free
                Surface(
                    shape = CircleShape,
                    color = freeColors.container,
                    contentColor = freeColors.onContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(TrendingUpIcon, contentDescription = null, modifier = Modifier.size(14.dp), tint = freeColors.accent)
                        Text(
                            text = stringResource(R.string.spending_hero_income_pill, formatSignedCents(model.confirmedIncomeCents)),
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        HeroBetrag(
            cents = model.confirmedExpensesCents,
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (comparison != null) {
            VergleichsZeile(
                comparison = comparison,
                showAvg = showAvg,
                onToggleAvg = onToggleAvg,
            )
        }

        if (model.confirmedExpensesCents > 0L) {
            val useWeeks = model.weeklyTotals.size >= 4
            val barPoints = if (useWeeks) {
                model.weeklyTotals.mapIndexed { idx, week ->
                    SaeulenPunkt(
                        label = stringResource(R.string.spending_bar_week_short, week.weekIndex),
                        cents = week.expensesCents,
                        hervorgehoben = idx == model.weeklyTotals.lastIndex,
                    )
                }
            } else {
                val recentDays = model.dailySeries.takeLast(8)
                val peakCents = recentDays.maxOfOrNull { it.expensesCents } ?: 0L
                val todayHasSpend = recentDays.lastOrNull()?.expensesCents?.let { it > 0L } == true
                recentDays.mapIndexed { idx, pt ->
                    val highlight = if (todayHasSpend) {
                        idx == recentDays.lastIndex
                    } else {
                        peakCents > 0L && pt.expensesCents == peakCents
                    }
                    SaeulenPunkt(
                        label = stringResource(R.string.spending_bar_day_short, pt.day.dayOfMonth),
                        cents = pt.expensesCents,
                        hervorgehoben = highlight,
                    )
                }
            }
            if (barPoints.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                SaeulenDiagramm(
                    punkte = barPoints,
                    beschreibung = stringResource(
                        R.string.spending_bar_chart_desc,
                        formatMonth(model.selectedMonth),
                        formatCents(model.confirmedExpensesCents),
                    ),
                    hoehe = 84.dp,
                )
            }
        }

        if (model.weeklyTotals.isNotEmpty() && model.confirmedExpensesCents > 0L) {
            val stateText = stringResource(if (showWeeks) R.string.state_expanded else R.string.state_collapsed)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.table_action)) { showWeeks = !showWeeks }
                    .semantics { stateDescription = stateText },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.spending_weeks_details_toggle),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    if (showWeeks) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(visible = showWeeks, enter = aufklappen(), exit = zuklappen()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                            betragStil = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VergleichsZeile(
    comparison: MonthlyComparison,
    showAvg: Boolean,
    onToggleAvg: (Boolean) -> Unit,
) {
    val expDelta = if (showAvg) comparison.expensesDeltaVsThreeMonthAvgCents else comparison.expensesDeltaVsPreviousCents
    val expPct = if (showAvg) comparison.expensesDeltaVsThreeMonthAvgPercent else comparison.expensesDeltaVsPreviousPercent
    val avgCents = comparison.threeMonthAvgExpensesCents

    val tone = when {
        expDelta == null || expDelta == 0L -> Tone.Neutral
        expDelta > 0L -> Tone.Attention
        else -> Tone.Free
    }
    val deltaIcon = when {
        expDelta == null || expDelta == 0L -> DashIcon
        expDelta > 0L -> TrendingUpIcon
        else -> TrendingDownIcon
    }
    val deltaLabel = when {
        expDelta == null -> null
        expDelta == 0L -> stringResource(if (showAvg) R.string.spending_compare_same_avg else R.string.spending_compare_same_prev)
        else -> {
            val amountOrPct = expPct?.let(::formatSignedPercent) ?: formatSignedCents(expDelta)
            when {
                showAvg && avgCents != null -> stringResource(R.string.spending_compare_vs_avg, amountOrPct, formatCents(avgCents))
                !showAvg && avgCents != null -> stringResource(R.string.spending_compare_vs_prev_with_avg, amountOrPct, formatCents(avgCents))
                else -> stringResource(R.string.spending_compare_vs_prev, amountOrPct)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (deltaLabel != null) {
            val badgeBg = if (tone == Tone.Neutral) MaterialTheme.colorScheme.surfaceContainerHigh else tone.colors().container
            val badgeFg = if (tone == Tone.Neutral) MaterialTheme.colorScheme.onSurfaceVariant else tone.colors().onContainer
            val iconTint = if (tone == Tone.Neutral) MaterialTheme.colorScheme.onSurfaceVariant else tone.colors().accent
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = badgeBg,
                contentColor = badgeFg,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(deltaIcon, contentDescription = null, modifier = Modifier.size(16.dp), tint = iconTint)
                    Text(
                        text = deltaLabel,
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        if (comparison.hasPreviousMonthData && comparison.threeMonthSampleCount > 0) {
            val avgTabLabel = if (comparison.threeMonthSampleCount >= 3) {
                stringResource(R.string.spending_compare_tab_avg)
            } else {
                stringResource(R.string.spending_compare_tab_avg_n, comparison.threeMonthSampleCount)
            }
            val stacked = LocalDensity.current.fontScale >= StackedFontScale
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                if (stacked) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SegmentAuswahlKnopf(
                            label = stringResource(R.string.spending_compare_tab_prev),
                            selected = !showAvg,
                            onClick = { onToggleAvg(false) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SegmentAuswahlKnopf(
                            label = avgTabLabel,
                            selected = showAvg,
                            onClick = { onToggleAvg(true) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        SegmentAuswahlKnopf(
                            label = stringResource(R.string.spending_compare_tab_prev),
                            selected = !showAvg,
                            onClick = { onToggleAvg(false) },
                            modifier = Modifier.weight(1f),
                        )
                        SegmentAuswahlKnopf(
                            label = avgTabLabel,
                            selected = showAvg,
                            onClick = { onToggleAvg(true) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentAuswahlKnopf(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(15.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(15.dp),
        color = bg,
        contentColor = fg,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                softWrap = false,
                maxLines = 1,
            )
        }
    }
}

/**
 * Kompakter Entwurfs-Posteingang als Material 3 Expressive Grouped List:
 * Tonal-Icon + Händler + Betrag + ruhige Meta-Zeile oben; darunter eine einzige aufgeräumte
 * Aktionszeile mit Kategorie-Dropdown-Chip (öffnet Bottom-Sheet inkl. Händler-Regel-Switch),
 * Verwerfen-Icon-Button und knackigem Bestätigen-Button.
 */
@Composable
private fun EntwurfsPosteingang(
    model: SpendingModel,
    onConfirm: ((String, String, Boolean) -> Unit)?,
    onDismiss: ((TransactionView) -> Unit)?,
    onEdit: ((TransactionView) -> Unit)?,
) {
    val allRevolut = model.drafts.all { it.source == TransactionSource.REVOLUT_PUSH }
    val title = pluralStringResource(
        if (allRevolut) R.plurals.spending_revolut_inbox_title else R.plurals.spending_drafts_inbox_title,
        model.draftCount,
        model.draftCount,
    )
    Abschnitt(title = title)
    Listengruppe {
        model.drafts.forEach { draft ->
            zeile {
                DraftCompactRow(
                    draft = draft,
                    today = model.today,
                    onConfirm = onConfirm,
                    onDismiss = onDismiss,
                    onEdit = onEdit,
                )
            }
        }
    }
}

@Composable
private fun DraftCompactRow(
    draft: TransactionView,
    today: LocalDate,
    onConfirm: ((String, String, Boolean) -> Unit)?,
    onDismiss: ((TransactionView) -> Unit)?,
    onEdit: ((TransactionView) -> Unit)?,
) {
    val isIncome = draft.direction == TransactionDirection.INCOME
    var selectedCategory by rememberSaveable(draft.id) { mutableStateOf(draft.category) }
    var rememberRule by rememberSaveable(draft.id) { mutableStateOf(true) }
    var pickerOpen by rememberSaveable(draft.id) { mutableStateOf(false) }
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    val metaLine = listOf(
        stringResource(draft.source.labelRes()),
        formatDay(draft.day, today),
    ).joinToString(" · ")
    val amountCents = if (isIncome) draft.amountCents else -draft.amountCents
    val amountColor = if (isIncome) AccuraTheme.colors.free.accent else MaterialTheme.colorScheme.onSurface
    val iconTone = categoryTone(selectedCategory, isIncome)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Raster.Rand, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val headerModifier = if (onEdit != null) {
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.action_edit)) { onEdit(draft) }
        } else {
            Modifier.fillMaxWidth()
        }
        Row(
            modifier = headerModifier,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconScheibe(
                icon = categoryIcon(selectedCategory, isIncome),
                tone = iconTone,
            )
            if (stacked) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(draft.merchant, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(metaLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Betrag(
                        cents = amountCents,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = amountColor,
                        autoShrink = true,
                        mitVorzeichen = isIncome,
                    )
                }
            } else {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(draft.merchant, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(metaLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Betrag(
                    cents = amountCents,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = amountColor,
                    mitVorzeichen = isIncome,
                )
            }
        }

        val categoryButton: @Composable (Modifier) -> Unit = { mod ->
            val pickDesc = stringResource(R.string.spending_draft_category_pick, draft.merchant)
            Surface(
                modifier = mod
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = pickDesc) { pickerOpen = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (stacked) {
                        Text(
                            text = selectedCategory,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    } else {
                        Text(
                            text = selectedCategory,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            softWrap = false,
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 13.sp, stepSize = 1.sp),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                categoryButton(Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onDismiss != null) {
                        TonalIconKnopf(
                            icon = Icons.Default.Close,
                            beschreibung = stringResource(R.string.spending_draft_dismiss_action),
                            onClick = { onDismiss(draft) },
                        )
                    }
                    if (onConfirm != null) {
                        TonalAktionsPille(
                            text = stringResource(R.string.spending_draft_confirm),
                            icon = Icons.Default.Check,
                            onClick = { onConfirm(draft.id, selectedCategory, rememberRule) },
                            flaeche = MaterialTheme.colorScheme.primary,
                            inhaltFarbe = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                categoryButton(Modifier.weight(1f))
                if (onDismiss != null) {
                    TonalIconKnopf(
                        icon = Icons.Default.Close,
                        beschreibung = stringResource(R.string.spending_draft_dismiss_action),
                        onClick = { onDismiss(draft) },
                    )
                }
                if (onConfirm != null) {
                    TonalAktionsPille(
                        text = stringResource(R.string.spending_draft_confirm),
                        icon = Icons.Default.Check,
                        onClick = { onConfirm(draft.id, selectedCategory, rememberRule) },
                        flaeche = MaterialTheme.colorScheme.primary,
                        inhaltFarbe = MaterialTheme.colorScheme.onPrimary,
                        innenHorizontal = 12.dp,
                        iconAbstand = 4.dp,
                    )
                }
            }
        }
    }

    if (pickerOpen) {
        KategorieWahlBlatt(
            merchant = draft.merchant,
            selectedCategory = selectedCategory,
            rememberRule = rememberRule,
            onToggleRemember = { rememberRule = it },
            onSelectCategory = { cat ->
                selectedCategory = cat
                pickerOpen = false
            },
            onDismiss = { pickerOpen = false },
        )
    }
}

/** Sauberes Bottom-Sheet zur Kategorie-Wahl eines Entwurfs inkl. Switch „Für diesen Händler merken“. */
@Composable
private fun KategorieWahlBlatt(
    merchant: String,
    selectedCategory: String,
    rememberRule: Boolean,
    onToggleRemember: (Boolean) -> Unit,
    onSelectCategory: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val categories = standardSpendingCategories()
    Blatt(
        titel = stringResource(R.string.spending_draft_category_sheet_title),
        onDismiss = onDismiss,
    ) {
        Text(
            text = merchant,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(Raster.SubKachel)
                .toggleable(value = rememberRule, role = Role.Switch, onValueChange = onToggleRemember),
            shape = Raster.SubKachel,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.spending_draft_remember_rule),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = rememberRule, onCheckedChange = null)
            }
        }
        Spacer(Modifier.height(4.dp))
        Listengruppe {
            categories.forEach { cat ->
                val isSelected = selectedCategory.equals(cat, ignoreCase = true)
                zeile {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable(role = Role.Button) { onSelectCategory(cat) }
                            .semantics { selected = isSelected }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconScheibe(
                            icon = categoryIcon(cat, isIncome = cat.equals("Einkommen", ignoreCase = true)),
                            tone = categoryTone(cat, isIncome = cat.equals("Einkommen", ignoreCase = true)),
                            groesse = 36.dp,
                            iconGroesse = 18.dp,
                        )
                        Text(
                            text = cat,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Ruhige Lebensmittel-Budget-Fokus-Karte mit dicker abgerundeter M3-Fortschrittsleiste, Restbetrag und Trend. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LebensmittelFokusKarte(
    comparison: CategoryBudgetComparison,
    delta: CategoryMonthlyDelta?,
    showAvg: Boolean,
) {
    val tone = if (comparison.overBudget) Tone.Attention else Tone.Free
    val colors = tone.colors()
    val textFarbe = tone.kachelText(betont = true)
    val zusatz = textFarbe.copy(alpha = 0.82f)
    val barFill = (comparison.usageBps.coerceIn(0, 10_000) / 10_000f)
    val stacked = LocalDensity.current.fontScale >= StackedFontScale

    val trendPct = if (showAvg) delta?.deltaVsThreeMonthAvgPercent else delta?.deltaVsPreviousPercent
    val trendDelta = if (showAvg) delta?.deltaVsThreeMonthAvgCents else delta?.deltaVsPreviousCents
    val trendText = when {
        trendDelta == null || trendDelta == 0L -> null
        trendPct != null -> "${if (trendDelta > 0L) "↑" else "↓"} ${formatSignedPercent(trendPct)}"
        else -> "${if (trendDelta > 0L) "↑" else "↓"} ${formatSignedCents(trendDelta)}"
    }

    Kachel(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
        tone = tone,
        betont = true,
        innen = Raster.Hauptkarte,
    ) {
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(34.dp),
                        shape = CircleShape,
                        color = colors.accent.copy(alpha = 0.18f),
                        contentColor = colors.accent,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(GroceriesIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(stringResource(R.string.spending_budget_groceries_badge), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                HeroBetrag(cents = comparison.spentCents, style = MaterialTheme.typography.headlineSmall, color = textFarbe)
                Text(
                    stringResource(R.string.spending_groceries_of_budget, formatCents(comparison.budgetCents)),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = zusatz,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = CircleShape,
                    color = colors.accent.copy(alpha = 0.18f),
                    contentColor = colors.accent,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(GroceriesIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = stringResource(R.string.spending_budget_groceries_badge),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.spending_groceries_of_budget, formatCents(comparison.budgetCents)),
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = zusatz,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    HeroBetrag(cents = comparison.spentCents, style = MaterialTheme.typography.titleLarge, color = textFarbe)
                    Text(
                        text = formatPercent(comparison.usagePercent),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = zusatz,
                    )
                }
            }
        }

        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(CircleShape)
                .background(textFarbe.copy(alpha = 0.14f)),
        ) {
            if (barFill > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barFill)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            }
        }

        val restText = if (comparison.overBudget) {
            stringResource(R.string.spending_groceries_over, formatCents(-comparison.remainingCents))
        } else {
            stringResource(R.string.spending_groceries_remaining, formatCents(comparison.remainingCents))
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = restText,
                style = MaterialTheme.typography.labelLarge.tabular(),
                fontWeight = FontWeight.Medium,
            )
            if (trendText != null) {
                Text(
                    text = trendText,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = zusatz,
                )
            }
        }
    }
}

/** Kompakte Übersicht weiterer Monatsbudgets (aktiv genutzte direkt sichtbar, 0-€-Budgets aufklappbar). */
@Composable
private fun WeitereBudgetsBereich(otherBudgets: List<CategoryBudgetComparison>) {
    val activeBudgets = remember(otherBudgets) { otherBudgets.filter { it.spentCents > 0L } }
    val idleBudgets = remember(otherBudgets) { otherBudgets.filter { it.spentCents == 0L } }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val visible = if (showAll) otherBudgets else activeBudgets

    if (visible.isNotEmpty()) {
        Listengruppe {
            visible.forEach { comp ->
                zeile {
                    BudgetCompactRow(comp)
                }
            }
        }
    }
    if (idleBudgets.isNotEmpty()) {
        val stateText = stringResource(if (showAll) R.string.state_expanded else R.string.state_collapsed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { showAll = !showAll }
                .semantics { stateDescription = stateText },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.spending_other_budgets_toggle, idleBudgets.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                if (showAll) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BudgetCompactRow(comparison: CategoryBudgetComparison) {
    val tone = if (comparison.overBudget) Tone.Attention else Tone.Free
    val barFill = (comparison.usageBps.coerceIn(0, 10_000) / 10_000f)
    val stacked = LocalDensity.current.fontScale >= StackedFontScale

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { }
            .padding(horizontal = Raster.Rand, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (stacked) {
            Text(comparison.category, style = MaterialTheme.typography.titleSmall)
            Text(
                text = "${formatCents(comparison.spentCents)} ${stringResource(R.string.spending_groceries_of_budget, formatCents(comparison.budgetCents))}",
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconScheibe(
                    icon = categoryIcon(comparison.category, isIncome = false),
                    tone = categoryTone(comparison.category, isIncome = false),
                    groesse = 32.dp,
                    iconGroesse = 16.dp,
                )
                Text(comparison.category, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(
                    text = "${formatCents(comparison.spentCents)} / ${formatCents(comparison.budgetCents)}",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            if (barFill > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barFill)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(tone.colors().accent),
                )
            }
        }
    }
}

/**
 * Kompakte Kategorien-Aufschlüsselung mit mehrfarbiger Segment-Leiste oben und je einer
 * aufgeräumten Zeile (Icon, Name, proportionaler Balken, Betrag, Prozent & Trend-Delta).
 */
@Composable
private fun KategorienAufschluesselung(
    categories: List<SpendingCategoryShare>,
    deltas: List<CategoryMonthlyDelta>,
    showAvg: Boolean,
) {
    Abschnitt(title = stringResource(R.string.spending_categories_section))
    val max = categories.maxOfOrNull { it.spentCents }?.coerceAtLeast(1L) ?: 1L
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        AccuraTheme.colors.reserve.accent,
        AccuraTheme.colors.free.accent,
        AccuraTheme.colors.debt.accent,
        AccuraTheme.colors.attention.accent,
    )
    val deltaByKey = remember(deltas) {
        deltas.associateBy { it.category.trim().lowercase(Locale.GERMAN) }
    }
    val stacked = LocalDensity.current.fontScale >= StackedFontScale

    Kachel(modifier = Modifier.fillMaxWidth(), innen = Raster.Hauptkarte) {
        SegmentLeiste(
            teile = categories.mapIndexed { idx, cat ->
                SegmentTeil(cat.spentCents, palette[idx % palette.size])
            },
            hoehe = 10.dp,
        )
        Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            categories.forEachIndexed { idx, category ->
                val accent = palette[idx % palette.size]
                val delta = deltaByKey[category.category.trim().lowercase(Locale.GERMAN)]
                val dCents = if (showAvg) delta?.deltaVsThreeMonthAvgCents else delta?.deltaVsPreviousCents
                val dPct = if (showAvg) delta?.deltaVsThreeMonthAvgPercent else delta?.deltaVsPreviousPercent
                val trendPart = when {
                    dCents == null || dCents == 0L -> null
                    dPct != null -> "${if (dCents > 0L) "↑" else "↓"} ${formatSignedPercent(dPct)}"
                    else -> "${if (dCents > 0L) "↑" else "↓"} ${formatSignedCents(dCents)}"
                }
                val shareText = formatPercent(category.sharePercent)
                val metaText = if (trendPart != null) {
                    stringResource(R.string.spending_category_meta_with_delta, shareText, trendPart)
                } else {
                    shareText
                }
                val fill = (category.spentCents.toFloat() / max).coerceIn(0f, 1f)

                Row(
                    modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconScheibe(
                        icon = categoryIcon(category.category, isIncome = false),
                        tone = categoryTone(category.category, isIncome = false),
                        groesse = 36.dp,
                        iconGroesse = 18.dp,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (stacked) {
                            Text(category.category, style = MaterialTheme.typography.titleSmall)
                            Betrag(category.spentCents, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, autoShrink = true)
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(category.category, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Betrag(category.spentCents, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        ) {
                            if (fill > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fill)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(accent),
                                )
                            }
                        }
                        Text(
                            text = metaText,
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Nach Tagen gruppierte Buchungsliste als Material 3 Expressive Grouped Lists inkl. tonalen Kategorie-Filtern. */
@Composable
private fun BuchungenBereich(
    model: SpendingModel,
    categoryFilter: String?,
    onSelectFilter: (String?) -> Unit,
    onEditTransaction: ((TransactionView) -> Unit)?,
    onRestoreTransaction: ((TransactionView) -> Unit)?,
) {
    Abschnitt(stringResource(R.string.spending_transactions_section))

    val availableCategories = remember(model.transactions) {
        model.transactions.map { it.category }.distinct()
    }
    if (availableCategories.size > 1) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TonalFilterPille(
                label = stringResource(R.string.spending_filter_all),
                selected = categoryFilter == null,
                onClick = { onSelectFilter(null) },
            )
            availableCategories.forEach { cat ->
                TonalFilterPille(
                    label = cat,
                    selected = categoryFilter == cat,
                    onClick = { onSelectFilter(cat) },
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
        val groupedByDay = remember(visibleTransactions) {
            visibleTransactions.groupBy { it.day }.entries.toList()
        }
        groupedByDay.forEach { (day, dayTxs) ->
            Text(
                text = formatDayGroupHeader(day, model.today),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
            )
            Listengruppe {
                dayTxs.forEach { tx ->
                    zeile {
                        val isIncome = tx.direction == TransactionDirection.INCOME
                        val sourceLabel = stringResource(tx.source.labelRes())
                        ListenZeile(
                            title = tx.merchant,
                            supporting = listOf(tx.category, sourceLabel).joinToString(" · "),
                            amountCents = if (isIncome) tx.amountCents else -tx.amountCents,
                            leading = {
                                IconScheibe(
                                    icon = categoryIcon(tx.category, isIncome),
                                    tone = categoryTone(tx.category, isIncome),
                                    groesse = 38.dp,
                                    iconGroesse = 19.dp,
                                )
                            },
                            onClick = onEditTransaction?.let { cb -> { cb(tx) } },
                            onClickLabel = if (onEditTransaction != null) stringResource(R.string.action_edit) else null,
                            innen = GruppenZeileInnen,
                            betragStil = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            betragFarbe = if (isIncome) AccuraTheme.colors.free.accent else Color.Unspecified,
                            mitVorzeichen = isIncome,
                        )
                    }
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                if (showDismissed) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
                            trailing = { Marke(stringResource(R.string.spending_action_restore), modifier = Modifier.padding(top = 4.dp)) },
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

/** Ruhige tonale Filter-Pille ohne 1-dp-Rahmen (mindestens 48 dp hoch). */
@Composable
private fun TonalFilterPille(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected },
        shape = CircleShape,
        color = bg,
        contentColor = fg,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                softWrap = false,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun formatDayGroupHeader(day: LocalDate, today: LocalDate): String {
    val formatted = formatDay(day, today)
    return when (day) {
        today -> stringResource(R.string.spending_day_today, formatted)
        today.minusDays(1) -> stringResource(R.string.spending_day_yesterday, formatted)
        else -> formatted
    }
}

private fun categoryIcon(category: String, isIncome: Boolean): ImageVector {
    if (isIncome) return TrendingUpIcon
    return when (category.trim().lowercase(Locale.GERMAN)) {
        "lebensmittel" -> GroceriesIcon
        "essen gehen" -> DiningIcon
        "transport", "mobilität" -> TransportIcon
        "wohnen" -> HomeIcon
        "freizeit" -> LeisureIcon
        "abo", "abos", "vertrag" -> SubscriptionsIcon
        "gesundheit" -> HealthIcon
        else -> CategoryIcon
    }
}

private fun categoryTone(category: String, isIncome: Boolean): Tone {
    if (isIncome) return Tone.Free
    return when (category.trim().lowercase(Locale.GERMAN)) {
        "lebensmittel" -> Tone.Free
        "transport", "mobilität" -> Tone.Neutral
        "wohnen", "abo", "abos", "vertrag" -> Tone.Debt
        "freizeit", "essen gehen" -> Tone.Reserve
        "gesundheit" -> Tone.Attention
        else -> Tone.Neutral
    }
}

private fun TransactionSource.labelRes(): Int = when (this) {
    TransactionSource.MANUAL -> R.string.spending_source_manual
    TransactionSource.REVOLUT_PUSH -> R.string.spending_source_revolut
    TransactionSource.CSV -> R.string.spending_source_csv
}
