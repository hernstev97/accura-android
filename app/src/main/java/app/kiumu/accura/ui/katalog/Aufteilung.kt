package app.kiumu.accura.ui.katalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiumu.accura.ui.theme.Raster
import app.kiumu.accura.ui.theme.fuellung

/** Ein Bogen des Rings: Gewicht (zum Beispiel Cent) und Farbe. Teile ohne positives Gewicht bekommen keinen Bogen. */
data class RingTeil(val gewicht: Long, val farbe: Color)

/** Lücke zwischen zwei Bögen in Grad. */
private const val LueckeGrad = 5f

/**
 * Ring nach Google Health: Bögen mit runden Enden und harmonischen Lücken auf einer weichen Spur,
 * in der Mitte eine klare Leit-Zahl. Die Bögen sind reine Darstellung; die genauen Werte stehen
 * darunter in [RingLegendeRaster] oder daneben als Text. Für TalkBack ist der Ring ein Eintrag mit [beschreibung].
 */
@Composable
fun Ring(
    teile: List<RingTeil>,
    beschreibung: String,
    modifier: Modifier = Modifier,
    staerke: Dp = 18.dp,
    spurFarbe: Color? = null,
    mitte: @Composable ColumnScope.() -> Unit,
) {
    val spur = spurFarbe ?: MaterialTheme.colorScheme.surfaceContainerHighest
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clearAndSetSemantics { contentDescription = beschreibung }
            .drawBehind {
                val stroke = staerke.toPx()
                val radius = (size.minDimension - stroke) / 2f
                drawCircle(spur, radius, center, style = Stroke(stroke))
                val positiv = teile.filter { it.gewicht > 0 }
                val summe = positiv.sumOf { it.gewicht }.toFloat()
                when {
                    summe <= 0f -> Unit
                    positiv.size == 1 -> drawCircle(positiv.single().farbe, radius, center, style = Stroke(stroke))
                    else -> {
                        // Runde Enden ragen um die halbe Strichbreite über den Bogen hinaus.
                        val kappe = Math.toDegrees((stroke / 2f / radius).toDouble()).toFloat()
                        val topLeft = Offset(center.x - radius, center.y - radius)
                        val bogenFlaeche = Size(radius * 2f, radius * 2f)
                        var start = -90f
                        positiv.forEach { teil ->
                            val bogen = teil.gewicht / summe * 360f
                            val sweep = (bogen - LueckeGrad - 2f * kappe).coerceAtLeast(0.5f)
                            val offset = if (bogen > LueckeGrad + 2f * kappe) {
                                LueckeGrad / 2f + kappe
                            } else {
                                bogen / 2f
                            }
                            drawArc(
                                color = teil.farbe,
                                startAngle = start + offset,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = bogenFlaeche,
                                style = Stroke(stroke, cap = StrokeCap.Round),
                            )
                            start += bogen
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(staerke + 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = mitte,
        )
    }
}

/** Eintrag einer sauberen 2×2-Legende unter einem [Ring]. */
data class RingLegendeEintrag(
    val name: String,
    val anteil: String?,
    val cents: Long,
    val tone: Tone,
)

/**
 * Symmetrische 2×2-Legende unter dem Google-Health-Ring (bei großer Schrift 1 Spalte):
 * ruhige tonale Sub-Flächen ohne Text über halben Balken, einheitliche Höhe und Grundlinien.
 */
@Composable
fun RingLegendeRaster(
    eintraege: List<RingLegendeEintrag>,
    modifier: Modifier = Modifier,
) {
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    val spalten = if (stacked) 1 else 2
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Raster.Eng)) {
        eintraege.chunked(spalten).forEach { reihe ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(Raster.Eng),
            ) {
                reihe.forEach { eintrag ->
                    RingLegendeKachel(
                        eintrag = eintrag,
                        stacked = stacked,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                repeat(spalten - reihe.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RingLegendeKachel(
    eintrag: RingLegendeEintrag,
    stacked: Boolean,
    modifier: Modifier = Modifier,
) {
    val rolle = eintrag.tone.colors()
    val achtung = eintrag.tone == Tone.Attention
    val flaeche = if (achtung) rolle.container else MaterialTheme.colorScheme.surfaceContainerHigh
    val hauptText = if (achtung) rolle.onContainer else MaterialTheme.colorScheme.onSurface
    val nebenText = if (achtung) rolle.onContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) { },
        shape = RoundedCornerShape(16.dp),
        color = flaeche,
        contentColor = hauptText,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(rolle.accent))
                Text(
                    text = eintrag.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = nebenText,
                    maxLines = if (stacked) Int.MAX_VALUE else 1,
                    modifier = Modifier.weight(1f),
                )
                eintrag.anteil?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        fontWeight = FontWeight.SemiBold,
                        color = hauptText,
                        softWrap = false,
                        maxLines = 1,
                    )
                }
            }
            Betrag(
                cents = eintrag.cents,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = hauptText,
                autoShrink = true,
            )
        }
    }
}

/**
 * Anteil-Pille (Bausteinkatalog): Name, Anteil in Prozent und Betrag.
 * Die Füllung im Farbton des Bogens zeigt den Anteil. Die Zahl steht immer als Text daneben.
 */
@Composable
fun AnteilPille(
    name: String,
    anteil: String?,
    cents: Long,
    tone: Tone,
    fuellung: Float,
    modifier: Modifier = Modifier,
) {
    val rolle = tone.colors()
    val achtung = tone == Tone.Attention
    val spur = if (achtung) rolle.container else MaterialTheme.colorScheme.surfaceContainerHigh
    val fuellFarbe = rolle.fuellung(spur)
    val breite = fuellung.coerceIn(0f, 1f)
    val text = if (achtung) rolle.onContainer else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(spur)
            .drawBehind {
                val x = size.width * breite
                if (x > 0f) drawRect(fuellFarbe, size = Size(x, size.height))
            }
            .semantics(mergeDescendants = true) { }
            .heightIn(min = 56.dp)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, style = MaterialTheme.typography.labelLarge, color = text, modifier = Modifier.weight(1f))
                anteil?.let { Text(it, style = MaterialTheme.typography.labelLarge.tabular(), color = text) }
            }
            Betrag(cents, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = text, autoShrink = true)
        }
    }
}

/** Legende zu einem Ring in einer Karte: Punkt in der Farbe des Bogens, Name, Betrag. */
@Composable
fun LegendenZeile(name: String, cents: Long?, farbe: Color, modifier: Modifier = Modifier, zusatz: String? = null) {
    Row(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(modifier = Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape).background(farbe))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.labelLarge)
            cents?.let { Betrag(it, style = MaterialTheme.typography.titleSmall, autoShrink = true) }
            zusatz?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
