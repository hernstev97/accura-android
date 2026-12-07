package app.kiumu.accura.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiumu.accura.R
import app.kiumu.accura.data.ViewState
import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.IncomePart
import app.kiumu.accura.data.model.IncomePartKey
import app.kiumu.accura.data.model.IncomeSplit
import app.kiumu.accura.data.model.MetricStatus
import app.kiumu.accura.data.model.NextRelief
import app.kiumu.accura.data.model.OverviewModel
import app.kiumu.accura.data.model.SalaryStatus
import app.kiumu.accura.data.model.Stand
import app.kiumu.accura.ui.format.formatCents
import app.kiumu.accura.ui.format.formatDay
import app.kiumu.accura.ui.format.formatMonth
import app.kiumu.accura.ui.format.formatMonthShort
import app.kiumu.accura.ui.format.formatPercent
import app.kiumu.accura.ui.katalog.Abschnitt
import app.kiumu.accura.ui.katalog.Ansicht
import app.kiumu.accura.ui.katalog.BankIcon
import app.kiumu.accura.ui.katalog.Betrag
import app.kiumu.accura.ui.katalog.BetragGross
import app.kiumu.accura.ui.katalog.CashIcon
import app.kiumu.accura.ui.katalog.ClockIcon
import app.kiumu.accura.ui.katalog.DatenalterChip
import app.kiumu.accura.ui.katalog.GruppenZeileInnen
import app.kiumu.accura.ui.katalog.HeroBetrag
import app.kiumu.accura.ui.katalog.IconScheibe
import app.kiumu.accura.ui.katalog.Kachel
import app.kiumu.accura.ui.katalog.KachelRaster
import app.kiumu.accura.ui.katalog.KennzahlBlatt
import app.kiumu.accura.ui.katalog.Leerzustand
import app.kiumu.accura.ui.katalog.LightbulbIcon
import app.kiumu.accura.ui.katalog.ListenZeile
import app.kiumu.accura.ui.katalog.Listengruppe
import app.kiumu.accura.ui.katalog.PocketIcon
import app.kiumu.accura.ui.katalog.RateLaeuftAusZeichen
import app.kiumu.accura.ui.katalog.ReceiptIcon
import app.kiumu.accura.ui.katalog.Ring
import app.kiumu.accura.ui.katalog.RingLegendeEintrag
import app.kiumu.accura.ui.katalog.RingLegendeRaster
import app.kiumu.accura.ui.katalog.RingTeil
import app.kiumu.accura.ui.katalog.SettingsIcon
import app.kiumu.accura.ui.katalog.StackedFontScale
import app.kiumu.accura.ui.katalog.TonalIconKnopf
import app.kiumu.accura.ui.katalog.Tone
import app.kiumu.accura.ui.katalog.TuneIcon
import app.kiumu.accura.ui.katalog.ViewStateHost
import app.kiumu.accura.ui.katalog.WalletIcon
import app.kiumu.accura.ui.katalog.WertKachel
import app.kiumu.accura.ui.katalog.colors
import app.kiumu.accura.ui.katalog.kachelText
import app.kiumu.accura.ui.katalog.kachelZusatz
import app.kiumu.accura.ui.katalog.tabular
import app.kiumu.accura.ui.theme.AccuraTheme
import app.kiumu.accura.ui.theme.Raster
import java.time.LocalDate
import java.time.YearMonth

/**
 * Übersicht im Google-Health- / Material-3-Expressive-System:
 * ruhige Kopfzeile mit runden Tonal-Icon-Buttons, großzügige Einkommens-Hero-Karte mit zentriertem
 * Multi-Segment-Ring über einer 2×2-Legende, Fokus-Karte „Bis zum nächsten Gehalt“ ohne Doppelung,
 * symmetrisches Bento-Raster sowie Konten und Pockets als M3 Expressive Grouped Lists.
 */
@Composable
fun OverviewScreen(
    state: ViewState<OverviewModel>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onStaendeAktualisieren: () -> Unit = {},
    onStartErsterfassung: (() -> Unit)? = null,
    openHintsCount: Int = 0,
    onOpenHints: (() -> Unit)? = null,
    pendingDraftsCount: Int = 0,
    monthSpentCents: Long = 0L,
    onOpenSpending: (() -> Unit)? = null,
    onEditAccount: ((String) -> Unit)? = null,
    onEditPocket: ((String) -> Unit)? = null,
    onOpenManage: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
) {
    ViewStateHost(
        state = state,
        onRetry = onRetry,
        modifier = modifier,
        empty = {
            Leerzustand(
                stringResource(R.string.overview_empty_title),
                stringResource(R.string.overview_empty_text),
                aktion = stringResource(R.string.overview_empty_action),
                onAktion = onStartErsterfassung ?: onStaendeAktualisieren,
            )
        },
    ) { model, banner ->
        Uebersicht(
            model = model,
            banner = banner,
            onStaendeAktualisieren = onStaendeAktualisieren,
            openHintsCount = openHintsCount,
            onOpenHints = onOpenHints,
            pendingDraftsCount = pendingDraftsCount,
            monthSpentCents = monthSpentCents,
            onOpenSpending = onOpenSpending,
            onEditAccount = onEditAccount,
            onEditPocket = onEditPocket,
            onOpenManage = onOpenManage,
            onOpenSettings = onOpenSettings,
        )
    }
}

@Composable
private fun Uebersicht(
    model: OverviewModel,
    banner: @Composable () -> Unit,
    onStaendeAktualisieren: () -> Unit,
    openHintsCount: Int,
    onOpenHints: (() -> Unit)?,
    pendingDraftsCount: Int,
    monthSpentCents: Long,
    onOpenSpending: (() -> Unit)?,
    onEditAccount: ((String) -> Unit)?,
    onEditPocket: ((String) -> Unit)?,
    onOpenManage: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
) {
    val today = model.today
    Ansicht(banner) {
        OverviewKopfzeile(
            model = model,
            onStaendeAktualisieren = onStaendeAktualisieren,
            onOpenManage = onOpenManage,
            onOpenSettings = onOpenSettings,
        )

        if (model.dataAge.staleCount > 0) {
            AlteStaendeBanner(
                staleCount = model.dataAge.staleCount,
                onStaendeAktualisieren = onStaendeAktualisieren,
            )
        }

        model.incomeSplit?.let { EinkommensHeroKarte(it) }

        AktivitaetsGruppe(
            today = today,
            openHintsCount = openHintsCount,
            onOpenHints = onOpenHints,
            pendingDraftsCount = pendingDraftsCount,
            monthSpentCents = monthSpentCents,
            onOpenSpending = onOpenSpending,
        )

        Abschnitt(stringResource(R.string.section_glance))
        BisGehaltFokusKarte(model)
        WichtigsteWerteBento(model)
        model.nextRelief?.let { NaechsterSpielraumKarte(it) }

        Konten(model, onEditAccount, onOpenManage)
        Pockets(model, onEditPocket)
    }
}

/**
 * Ruhige Kopfzeile: Begrüßung, Monat und dezente Frische-Meta-Zeile links; runde Tonal-Icon-Buttons
 * rechts. Bei großer Schrift wandern Untertitel und Meta-Zeile unter die Kopfzeile.
 */
@Composable
private fun OverviewKopfzeile(
    model: OverviewModel,
    onStaendeAktualisieren: () -> Unit,
    onOpenManage: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
) {
    val today = model.today
    val hasStale = model.dataAge.staleCount > 0
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    val oldestDay = model.dataAge.oldestDay
    val freshMeta = if (!hasStale && oldestDay != null) {
        if ((model.dataAge.oldestAgeDays ?: 0) == 0) {
            stringResource(R.string.overview_stands_fresh_today)
        } else {
            stringResource(R.string.overview_stands_fresh_from, formatDay(oldestDay, today))
        }
    } else {
        null
    }

    val aktionen: @Composable () -> Unit = {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TonalIconKnopf(
                icon = Icons.Default.Refresh,
                beschreibung = stringResource(R.string.action_update_stands),
                onClick = onStaendeAktualisieren,
                flaeche = if (hasStale) AccuraTheme.colors.attention.container else MaterialTheme.colorScheme.surfaceContainerHigh,
                inhaltFarbe = if (hasStale) AccuraTheme.colors.attention.onContainer else MaterialTheme.colorScheme.onSurface,
                indikatorFarbe = if (hasStale) AccuraTheme.colors.attention.accent else AccuraTheme.colors.free.accent,
            )
            when {
                onOpenManage != null -> TonalIconKnopf(
                    icon = TuneIcon,
                    beschreibung = stringResource(R.string.menu_manage),
                    onClick = onOpenManage,
                )
                onOpenSettings != null -> TonalIconKnopf(
                    icon = SettingsIcon,
                    beschreibung = stringResource(R.string.menu_settings),
                    onClick = onOpenSettings,
                )
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.overview_greeting),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                if (!stacked) {
                    Text(
                        text = stringResource(R.string.overview_month, formatMonth(YearMonth.from(today))),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            aktionen()
        }
        if (stacked) {
            Text(
                text = stringResource(R.string.overview_month, formatMonth(YearMonth.from(today))),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (freshMeta != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 5.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(AccuraTheme.colors.free.accent),
                )
                Text(
                    text = freshMeta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Kompakte, freundliche Bernstein-Pille, die nur erscheint, wenn Stände wirklich veraltet sind. */
@Composable
private fun AlteStaendeBanner(
    staleCount: Int,
    onStaendeAktualisieren: () -> Unit,
) {
    val colors = AccuraTheme.colors.attention
    Kachel(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
        tone = Tone.Attention,
        betont = true,
        shape = Raster.SubKachel,
        innen = 14.dp,
        onClick = onStaendeAktualisieren,
        onClickLabel = stringResource(R.string.action_update_stands),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = CircleShape,
                color = colors.accent.copy(alpha = 0.16f),
                contentColor = colors.accent,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(ClockIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.overview_stale_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    pluralStringResource(R.plurals.overview_stale_text, staleCount, staleCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onContainer.copy(alpha = 0.85f),
                )
            }
        }
    }
}

/**
 * Großzügige Google-Health-Hero-Karte (28 dp Radius): zentrierter Multi-Segment-Ring mit klarer
 * Leit-Zahl in der Mitte über einer symmetrischen 2×2-Legende ohne Text auf Balken.
 */
@Composable
private fun EinkommensHeroKarte(split: IncomeSplit) {
    val frei = split.parts.firstOrNull { it.key == IncomePartKey.FREE }
    val ueberplant = (frei?.cents ?: 0L) < 0L
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    val anteile = split.parts.map { part -> part.anzeige() }
    val mitteFarbe = if (ueberplant) AccuraTheme.colors.attention.accent else MaterialTheme.colorScheme.onSurface
    val mitteUnterFarbe = if (ueberplant) AccuraTheme.colors.attention.accent else MaterialTheme.colorScheme.onSurfaceVariant

    Kachel(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        innen = Raster.Hauptkarte,
    ) {
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.overview_hero_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.overview_hero_income, formatCents(split.incomeCents)),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.overview_hero_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.overview_hero_income, formatCents(split.incomeCents)),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Ring(
                teile = split.parts.map { RingTeil(it.cents, it.tone().colors().accent) },
                beschreibung = stringResource(
                    R.string.overview_ring_description,
                    formatCents(split.incomeCents),
                    anteile.joinToString(", ") { "${it.name} ${it.prozent ?: formatCents(it.part.cents)}" },
                ),
                modifier = Modifier.width(if (stacked) 216.dp else 176.dp),
                staerke = 16.dp,
            ) {
                frei?.let { f ->
                    HeroBetrag(
                        cents = f.cents,
                        style = MaterialTheme.typography.headlineMedium,
                        color = mitteFarbe,
                        textAlign = TextAlign.Center,
                    )
                    val statusWort = stringResource(if (ueberplant) R.string.ring_center_overdrawn else R.string.ring_center_free)
                    val unterText = f.sharePercent?.let {
                        stringResource(R.string.overview_ring_center_sub, statusWort, formatPercent(it.coerceAtLeast(-999)))
                    } ?: statusWort
                    BetragGross(
                        text = unterText,
                        style = MaterialTheme.typography.labelMedium,
                        color = mitteUnterFarbe,
                        minFontSize = 8.sp,
                    )
                }
            }
        }

        RingLegendeRaster(
            eintraege = anteile.map { a ->
                RingLegendeEintrag(
                    name = a.name,
                    anteil = a.prozent,
                    cents = a.part.cents,
                    tone = a.tone,
                )
            },
        )
    }
}

@Composable
private fun AktivitaetsGruppe(
    today: LocalDate,
    openHintsCount: Int,
    onOpenHints: (() -> Unit)?,
    pendingDraftsCount: Int,
    monthSpentCents: Long,
    onOpenSpending: (() -> Unit)?,
) {
    val showHints = openHintsCount > 0 && onOpenHints != null
    val showSpending = (pendingDraftsCount > 0 || monthSpentCents > 0L) && onOpenSpending != null
    if (!showHints && !showSpending) return

    Listengruppe {
        if (showHints) {
            zeile {
                ListenZeile(
                    title = stringResource(R.string.hints_overview_teaser_title),
                    supporting = pluralStringResource(R.plurals.hints_open_count, openHintsCount, openHintsCount),
                    leading = { IconScheibe(LightbulbIcon, Tone.Free) },
                    onClick = onOpenHints,
                    onClickLabel = stringResource(R.string.hints_overview_teaser_action),
                    innen = GruppenZeileInnen,
                )
            }
        }
        if (showSpending) {
            zeile {
                val parts = buildList {
                    if (pendingDraftsCount > 0) {
                        add(pluralStringResource(R.plurals.drafts_open_count, pendingDraftsCount, pendingDraftsCount))
                    }
                    if (monthSpentCents > 0L) {
                        add(
                            stringResource(
                                R.string.spending_overview_teaser_spent,
                                formatCents(monthSpentCents),
                                formatMonth(YearMonth.from(today)),
                            ),
                        )
                    }
                }
                ListenZeile(
                    title = stringResource(R.string.spending_overview_teaser_title),
                    supporting = parts.joinToString(" · "),
                    leading = {
                        IconScheibe(
                            ReceiptIcon,
                            if (pendingDraftsCount > 0) Tone.Reserve else Tone.Neutral,
                        )
                    },
                    onClick = onOpenSpending,
                    onClickLabel = stringResource(R.string.spending_overview_teaser_action),
                    innen = GruppenZeileInnen,
                )
            }
        }
    }
}

/**
 * Fokus-Karte „Bis zum nächsten Gehalt“: vereint verfügbaren Betrag, verbleibende Tage sowie
 * Tages- und Wochenrahmen an einem Ort — ohne doppelte Anzeige in zwei Karten.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BisGehaltFokusKarte(model: OverviewModel) {
    val metric = model.availableUntilSalary
    val salaryMissing = model.salaryStatus == SalaryStatus.MISSING
    val availableCents = metric.value
    val isNegative = (availableCents ?: 0L) < 0L
    val tone = when {
        salaryMissing -> Tone.Neutral
        isNegative -> Tone.Attention
        else -> Tone.Neutral
    }
    val betont = !salaryMissing
    val textFarbe = tone.kachelText(betont)
    val zusatz = tone.kachelZusatz(betont)
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    val days = model.daysUntilSalary?.takeIf { it > 0 }
    val dailyCents = model.dailyAllowance.value
    val weeklyCents = model.weeklyAllowance?.value
    val isPartialWeek = days != null && days < 7
    var sheetOpen by rememberSaveable(metric.key) { mutableStateOf(false) }

    Kachel(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
        tone = tone,
        betont = betont,
        shape = MaterialTheme.shapes.extraLarge,
        innen = Raster.Hauptkarte,
        onClick = { sheetOpen = true },
        onClickLabel = stringResource(R.string.how_calculated_open),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.overview_until_salary_title),
                style = MaterialTheme.typography.labelLarge,
                color = zusatz,
            )
            if (days != null && !salaryMissing) {
                Surface(
                    shape = CircleShape,
                    color = textFarbe.copy(alpha = 0.12f),
                    contentColor = textFarbe,
                ) {
                    Text(
                        text = pluralStringResource(R.plurals.days_count, days, days.toString()),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        if (salaryMissing || availableCents == null) {
            Text(
                text = salaryMissingHint(model.salaryStatus) ?: stringResource(R.string.value_unavailable),
                style = MaterialTheme.typography.headlineSmall,
            )
        } else {
            HeroBetrag(
                cents = availableCents,
                style = MaterialTheme.typography.displaySmall,
                color = textFarbe,
            )
        }

        if (!salaryMissing && isNegative) {
            Text(
                text = stringResource(R.string.overview_until_salary_negative),
                style = MaterialTheme.typography.bodySmall,
                color = zusatz,
            )
        } else if (!salaryMissing && dailyCents != null) {
            val weeklyLabel = stringResource(
                if (isPartialWeek) R.string.allowance_partial_week_label else R.string.allowance_weekly_label,
            )
            val dailyLabel = stringResource(R.string.allowance_daily_label)
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                shape = RoundedCornerShape(14.dp),
                color = textFarbe.copy(alpha = 0.08f),
                contentColor = textFarbe,
            ) {
                when {
                    weeklyCents == null -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(dailyLabel, style = MaterialTheme.typography.labelMedium, color = zusatz)
                            Betrag(
                                cents = dailyCents,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = textFarbe,
                                autoShrink = true,
                            )
                        }
                    }
                    stacked -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column {
                                Text(dailyLabel, style = MaterialTheme.typography.labelSmall, color = zusatz)
                                Betrag(dailyCents, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, autoShrink = true)
                            }
                            Column {
                                Text(weeklyLabel, style = MaterialTheme.typography.labelSmall, color = zusatz)
                                Betrag(weeklyCents, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, autoShrink = true)
                            }
                        }
                    }
                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(dailyLabel, style = MaterialTheme.typography.labelSmall, color = zusatz)
                                Betrag(dailyCents, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, autoShrink = true)
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(28.dp)
                                    .background(textFarbe.copy(alpha = 0.2f)),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(weeklyLabel, style = MaterialTheme.typography.labelSmall, color = zusatz)
                                Betrag(weeklyCents, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, autoShrink = true)
                            }
                        }
                    }
                }
            }
        }

        if (metric.status == MetricStatus.STALE) {
            DatenalterChip(metric, model.today, modifier = Modifier.padding(top = 4.dp))
        }
    }

    if (sheetOpen) {
        KennzahlBlatt(
            title = stringResource(R.string.overview_until_salary_title),
            metric = metric,
            today = model.today,
            onDismiss = { sheetOpen = false },
            supporting = days?.let { pluralStringResource(R.plurals.allowance_days_remaining, it, it) },
            missingHint = salaryMissingHint(model.salaryStatus),
        )
    }
}

/**
 * Symmetrisches 2-Spalten-Bento-Raster mit gleicher Höhe und Grundlinie:
 * Jetzt verfügbar | Rücklagen, darunter Puffer | Restschuld (bzw. Puffer vollbreit ohne Schulden).
 */
@Composable
private fun WichtigsteWerteBento(model: OverviewModel) {
    val today = model.today
    val hasDebts = (model.debtRemaining.value ?: 0L) > 0L
    val kacheln = buildList<@Composable (Modifier) -> Unit> {
        add { mod ->
            WertKachel(
                title = stringResource(R.string.tile_available_now),
                metric = model.accountsTotal,
                today = today,
                modifier = mod,
                tone = Tone.Neutral,
                supporting = stringResource(R.string.tile_available_now_text),
            )
        }
        add { mod ->
            WertKachel(
                title = stringResource(R.string.tile_reserves),
                metric = model.pocketsTotal,
                today = today,
                modifier = mod,
                tone = Tone.Reserve,
                supporting = stringResource(R.string.overview_tile_reserves_short),
            )
        }
        if (hasDebts) {
            add { mod ->
                WertKachel(
                    title = stringResource(R.string.metric_buffer),
                    metric = model.bufferMonths,
                    today = today,
                    modifier = mod,
                    tone = Tone.Reserve,
                    supporting = stringResource(R.string.overview_tile_buffer_short),
                )
            }
            add { mod ->
                WertKachel(
                    title = stringResource(R.string.overview_debt_remaining),
                    metric = model.debtRemaining,
                    today = today,
                    modifier = mod,
                    tone = Tone.Debt,
                    supporting = stringResource(R.string.overview_tile_debt_short),
                )
            }
        }
    }
    KachelRaster(kacheln)
    if (!hasDebts) {
        WertKachel(
            title = stringResource(R.string.metric_buffer),
            metric = model.bufferMonths,
            today = today,
            modifier = Modifier.fillMaxWidth(),
            tone = Tone.Reserve,
            supporting = stringResource(R.string.tile_buffer_text),
        )
    }
}

/**
 * Nächster Spielraum: ruhige tonale Salbei-Fläche mit dem weichen Stern als einzigem Expressive-Akzent.
 */
@Composable
private fun NaechsterSpielraumKarte(relief: NextRelief) {
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    val textFarbe = Tone.Free.kachelText(betont = true)
    val zusatz = textFarbe.copy(alpha = 0.82f)
    val lenders = relief.events.joinToString { it.lender }
    val monthText = formatMonthShort(relief.freeFromMonth)

    Kachel(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
        tone = Tone.Free,
        betont = true,
        innen = Raster.Rand,
    ) {
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RateLaeuftAusZeichen(groesse = 40.dp)
                    Text(
                        text = stringResource(R.string.relief_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                }
                Text(
                    text = stringResource(R.string.overview_relief_compact, lenders, monthText),
                    style = MaterialTheme.typography.bodyMedium,
                    color = zusatz,
                )
                HeroBetrag(
                    cents = relief.monthlyReliefCents,
                    style = MaterialTheme.typography.headlineSmall,
                    color = textFarbe,
                    mitVorzeichen = true,
                )
                relief.freeAfterCents?.let { after ->
                    Text(
                        text = stringResource(R.string.overview_relief_after_compact, formatCents(after)),
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = zusatz,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RateLaeuftAusZeichen(groesse = 44.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.relief_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.overview_relief_compact, lenders, monthText),
                        style = MaterialTheme.typography.bodySmall,
                        color = zusatz,
                    )
                    relief.freeAfterCents?.let { after ->
                        Text(
                            text = stringResource(R.string.overview_relief_after_compact, formatCents(after)),
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = zusatz,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    HeroBetrag(
                        cents = relief.monthlyReliefCents,
                        style = MaterialTheme.typography.titleLarge,
                        color = textFarbe,
                        mitVorzeichen = true,
                    )
                    Text(
                        text = stringResource(R.string.budget_per_month),
                        style = MaterialTheme.typography.labelSmall,
                        color = zusatz,
                    )
                }
            }
        }
    }
}

/** Konten als Material 3 Expressive Grouped Card mit harmonischen Tonal-Icon-Kreisen und Gesamtzeile. */
@Composable
private fun Konten(
    model: OverviewModel,
    onEditAccount: ((String) -> Unit)? = null,
    onOpenManage: (() -> Unit)? = null,
) {
    Abschnitt(
        title = stringResource(R.string.section_accounts),
        aktion = if (onOpenManage != null) {
            {
                TextButton(
                    onClick = onOpenManage,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.action_manage_data))
                }
            }
        } else {
            null
        },
    )
    if (model.accounts.isEmpty()) return
    val today = model.today
    Listengruppe {
        model.accounts.forEach { account ->
            zeile {
                ListenZeile(
                    title = account.name,
                    supporting = listOfNotNull(
                        stringResource(account.kind.labelRes()),
                        standShortText(account.stand, today),
                    ).joinToString(" · "),
                    amountCents = account.stand?.cents,
                    leading = { IconScheibe(account.kind.icon(), Tone.Neutral) },
                    trailing = account.stand?.takeIf { it.stale }?.let { stand ->
                        { DatenalterChip(stand.day, stand.ageDays, stale = true, today = today, modifier = Modifier.padding(top = 4.dp)) }
                    },
                    onClick = onEditAccount?.let { cb -> { cb(account.id) } },
                    onClickLabel = if (onEditAccount != null) stringResource(R.string.action_edit) else null,
                    innen = GruppenZeileInnen,
                    betragStil = MaterialTheme.typography.titleMedium,
                )
            }
        }
        zeile(fuss = true) {
            ListenZeile(
                title = stringResource(R.string.accounts_total),
                amountCents = model.accountsTotal.value,
                innen = GruppenZeileInnen,
                betragStil = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/** Pockets als Material 3 Expressive Grouped Card mit Tonal-Icon-Kreisen und Gesamtzeile. */
@Composable
private fun Pockets(model: OverviewModel, onEditPocket: ((String) -> Unit)? = null) {
    if (model.pockets.isEmpty()) return
    val today = model.today
    Abschnitt(
        title = stringResource(R.string.section_pockets),
        untertitel = stringResource(R.string.pockets_note),
    )
    Listengruppe {
        model.pockets.forEach { pocket ->
            zeile {
                val stand = pocket.stand
                ListenZeile(
                    title = pocket.name,
                    supporting = standShortText(stand, today),
                    amountCents = stand?.cents,
                    leading = { IconScheibe(PocketIcon, Tone.Reserve) },
                    trailing = stand?.takeIf { it.stale }?.let { s ->
                        { DatenalterChip(s.day, s.ageDays, stale = true, today = today, modifier = Modifier.padding(top = 4.dp)) }
                    },
                    onClick = onEditPocket?.let { cb -> { cb(pocket.id) } },
                    onClickLabel = if (onEditPocket != null) stringResource(R.string.action_edit) else null,
                    innen = GruppenZeileInnen,
                    betragStil = MaterialTheme.typography.titleMedium,
                )
            }
        }
        zeile(fuss = true) {
            ListenZeile(
                title = stringResource(R.string.accounts_total),
                amountCents = model.pocketsTotal.value,
                innen = GruppenZeileInnen,
                betragStil = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/** „Gehaltstag eintragen“ statt einer Zahl, solange der Gehaltstag fehlt. */
@Composable
fun salaryMissingHint(status: SalaryStatus): String? = when (status) {
    SalaryStatus.SET -> null
    SalaryStatus.MISSING -> stringResource(R.string.salary_missing_value)
}

/** Ruhige Kurzform des Standdatums („heute“, „3. Aug.“); alte Stände zeigt der Chip. */
@Composable
private fun standShortText(stand: Stand?, today: LocalDate): String? = when {
    stand == null -> stringResource(R.string.account_no_stand)
    stand.stale -> null
    stand.ageDays == 0 -> stringResource(R.string.overview_stand_today_short)
    else -> stringResource(R.string.overview_stand_from_short, formatDay(stand.day, today))
}

private class AnteilAnzeige(val part: IncomePart, val name: String, val prozent: String?, val tone: Tone)

@Composable
private fun IncomePart.anzeige(): AnteilAnzeige {
    val tone = if (key == IncomePartKey.FREE && cents < 0) Tone.Attention else tone()
    return AnteilAnzeige(this, stringResource(key.labelRes()), sharePercent?.let(::formatPercent), tone)
}

private fun AccountKind.labelRes(): Int = when (this) {
    AccountKind.BANK -> R.string.account_kind_bank
    AccountKind.WALLET -> R.string.account_kind_wallet
    AccountKind.CASH -> R.string.account_kind_cash
}

private fun AccountKind.icon(): ImageVector = when (this) {
    AccountKind.BANK -> BankIcon
    AccountKind.WALLET -> WalletIcon
    AccountKind.CASH -> CashIcon
}

private fun IncomePartKey.labelRes(): Int = when (this) {
    IncomePartKey.EXPENSES -> R.string.split_expenses
    IncomePartKey.RATES -> R.string.split_rates
    IncomePartKey.RESERVES -> R.string.split_reserves
    IncomePartKey.FREE -> R.string.split_free
}

private fun IncomePart.tone(): Tone = when (key) {
    IncomePartKey.EXPENSES -> Tone.Neutral
    IncomePartKey.RATES -> Tone.Debt
    IncomePartKey.RESERVES -> Tone.Reserve
    IncomePartKey.FREE -> Tone.Free
}
