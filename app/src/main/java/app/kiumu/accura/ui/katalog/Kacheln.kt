@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package app.kiumu.accura.ui.katalog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiumu.accura.R
import app.kiumu.accura.data.model.Metric
import app.kiumu.accura.data.model.MetricStatus
import app.kiumu.accura.ui.theme.Raster
import java.time.LocalDate

/*
 * Kachelsystem nach Google Health / Material 3 Expressive: großzügige tonale Flächen (24–28 dp),
 * fein abgestuft statt 1-dp-Rahmen. Klare 3-Stufen-Hierarchie pro Kachel (leises Label → starke
 * Hauptzahl → max. 1 kurze Kontextzeile) mit einheitlichen Grundlinien im Bento-Raster.
 */

/** Fläche einer Kachel: gedämpft für den Rest, kräftig (Fläche der Farbrolle) für den Fokus. */
@Composable
fun Tone.kachelFlaeche(betont: Boolean): Color = if (betont) colors().container else MaterialTheme.colorScheme.surfaceContainer

/** Text auf einer Kachel. */
@Composable
fun Tone.kachelText(betont: Boolean): Color = if (betont) colors().onContainer else MaterialTheme.colorScheme.onSurface

/** Zusatztext auf einer Kachel: auf gedämpfter Fläche etwas leiser, auf kräftiger die Textfarbe der Rolle. */
@Composable
fun Tone.kachelZusatz(betont: Boolean): Color = if (betont) colors().onContainer else MaterialTheme.colorScheme.onSurfaceVariant

/**
 * Kachel: tonale Fläche mit Radius 24 dp (oder [shape], z. B. 28 dp für Hero-Karten).
 * Mit [onClick] ist die ganze Kachel ein Ziel ab 48 dp.
 */
@Composable
fun Kachel(
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Neutral,
    betont: Boolean = false,
    innen: Dp = Raster.Rand,
    shape: Shape = MaterialTheme.shapes.large,
    flaeche: Color? = null,
    textFarbe: Color? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val click = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
    } else {
        Modifier
    }
    Surface(
        modifier = modifier,
        shape = shape,
        color = flaeche ?: tone.kachelFlaeche(betont),
        contentColor = textFarbe ?: tone.kachelText(betont),
    ) {
        Column(
            modifier = Modifier.then(click).heightIn(min = 48.dp).padding(innen),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

/**
 * Wert-Kachel mit strenger 3-Stufen-Hierarchie: leises Label → starke Hauptzahl ([HeroBetragText])
 * → kurze Kontextzeile. Im [KachelRaster] teilen sich benachbarte Kacheln Höhe und Grundlinie.
 * Ein Tipp öffnet das Blatt mit Datenalter, Art und „So gerechnet“.
 */
@Composable
fun WertKachel(
    title: String,
    metric: Metric,
    today: LocalDate,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Neutral,
    betont: Boolean = false,
    supporting: String? = null,
    missingHint: String? = null,
) {
    var offen by rememberSaveable(metric.key) { mutableStateOf(false) }
    val hint = missingHintFor(metric, missingHint)
    val zusatz = tone.kachelZusatz(betont)
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    Kachel(
        modifier = modifier,
        tone = tone,
        betont = betont,
        onClick = { offen = true },
        onClickLabel = stringResource(R.string.how_calculated_open),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Raster.Eng), verticalAlignment = Alignment.CenterVertically) {
            if (!betont) RollenPunkt(tone, groesse = 8.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = zusatz,
                maxLines = if (stacked) Int.MAX_VALUE else 1,
                modifier = Modifier.weight(1f),
            )
        }
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.titleMedium, color = zusatz)
        } else {
            HeroBetragText(
                text = metricDisplayValue(metric),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        supporting?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = zusatz,
                maxLines = if (stacked) Int.MAX_VALUE else 2,
            )
        }
        if (metric.status != MetricStatus.OK) {
            Spacer(Modifier.weight(1f))
            FlowRow(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(Raster.Eng),
                verticalArrangement = Arrangement.spacedBy(Raster.Eng),
            ) {
                when (metric.status) {
                    MetricStatus.UNAVAILABLE -> NichtBerechenbarChip()
                    MetricStatus.STALE -> DatenalterChip(metric, today)
                    MetricStatus.OK -> Unit
                }
            }
        }
    }
    if (offen) KennzahlBlatt(title, metric, today, onDismiss = { offen = false }, supporting = supporting, missingHint = missingHint)
}

/** Kleiner Punkt in der Akzentfarbe einer Rolle, vor dem Namen einer gedämpften Kachel. */
@Composable
fun RollenPunkt(tone: Tone, modifier: Modifier = Modifier, groesse: Dp = 10.dp) {
    Box(modifier = modifier.size(groesse).clip(CircleShape).background(tone.colors().accent))
}

/**
 * Dezenter, runder Tonal-Icon-Button (mindestens 48 × 48 dp) für Kopfzeilen-Aktionen.
 * Optional mit kleinem Status-Indikatorpunkt ([indikatorFarbe]), z. B. für Frische der Stände.
 */
@Composable
fun TonalIconKnopf(
    icon: ImageVector,
    beschreibung: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    flaeche: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    inhaltFarbe: Color = MaterialTheme.colorScheme.onSurface,
    indikatorFarbe: Color? = null,
    enabled: Boolean = true,
) {
    val effektiveFlaeche = when {
        flaeche == Color.Transparent -> Color.Transparent
        enabled -> flaeche
        else -> flaeche.copy(alpha = 0.45f)
    }
    val effektiverInhalt = if (enabled) inhaltFarbe else inhaltFarbe.copy(alpha = 0.34f)
    Surface(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = beschreibung },
        shape = CircleShape,
        color = effektiveFlaeche,
        contentColor = effektiverInhalt,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(21.dp))
            if (indikatorFarbe != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 10.dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(indikatorFarbe)
                        .border(1.5.dp, effektiveFlaeche, CircleShape),
                )
            }
        }
    }
}

/**
 * Kompakte tonale Aktions-Pille (mindestens 48 dp hoch, ganz rund) ohne harten 1-dp-Rahmen.
 */
@Composable
fun TonalAktionsPille(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    flaeche: Color = MaterialTheme.colorScheme.primaryContainer,
    inhaltFarbe: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    beschreibung: String? = null,
    innenHorizontal: Dp = 14.dp,
    iconAbstand: Dp = 6.dp,
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .let { mod -> if (beschreibung != null) mod.semantics { contentDescription = beschreibung } else mod },
        shape = CircleShape,
        color = flaeche,
        contentColor = inhaltFarbe,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = innenHorizontal, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(iconAbstand, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, softWrap = false, maxLines = 1)
        }
    }
}

/**
 * Kacheln im Raster: zwei Spalten, ab 130 % Schrift eine Spalte, damit kein Betrag schrumpfen oder
 * brechen muss. Kacheln einer Zeile sind gleich hoch.
 */
@Composable
fun KachelRaster(items: List<@Composable (Modifier) -> Unit>, modifier: Modifier = Modifier, spalten: Int = 2) {
    val columns = if (LocalDensity.current.fontScale >= StackedFontScale) 1 else spalten
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Raster.Luecke)) {
        items.chunked(columns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(Raster.Luecke),
            ) {
                row.forEach { item -> item(Modifier.weight(1f).fillMaxHeight()) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Pillen-Knopf für die Hauptaktion einer Ansicht (Google Health: „Eintragen“, „Starten“): 56 dp hoch,
 * ganz rund, Fläche „primaryContainer“. Beim Drücken wird die Form etwas eckiger (Material 3 Expressive).
 */
@Composable
fun PillenKnopf(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val hoehe = ButtonDefaults.MediumContainerHeight
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(hoehe),
        modifier = modifier.heightIn(min = hoehe),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        contentPadding = ButtonDefaults.contentPaddingFor(hoehe),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(hoehe)))
            Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(hoehe)))
        }
        Text(text, style = ButtonDefaults.textStyleFor(hoehe))
    }
}

/**
 * Unteres Blatt für Einzelheiten zu einer Zahl oder einem Posten. Schließt mit Wischen, Zurück oder
 * Tipp daneben; der Griff oben ist für TalkBack ein eigenes Ziel.
 */
@Composable
fun Blatt(titel: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = Raster.Rand, end = Raster.Rand, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(Raster.Eng),
        ) {
            Text(titel, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}

/** Blatt zu einer Kennzahl: Wert, Zustand (Datenalter, Art) und „So gerechnet“. */
@Composable
fun KennzahlBlatt(
    title: String,
    metric: Metric,
    today: LocalDate,
    onDismiss: () -> Unit,
    supporting: String? = null,
    missingHint: String? = null,
) {
    Blatt(titel = title, onDismiss = onDismiss) {
        val hint = missingHintFor(metric, missingHint)
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.headlineSmall)
        } else {
            BetragGross(metricDisplayValue(metric), style = MaterialTheme.typography.displaySmall)
        }
        supporting?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        ZustandsChips(metric, today)
        Text(
            stringResource(R.string.how_calculated),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = Raster.Eng).semantics { heading() },
        )
        Rechenweg(metric)
    }
}
