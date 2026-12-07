package app.kiumu.accura.ui.katalog

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kiumu.accura.ui.format.formatCents
import app.kiumu.accura.ui.format.formatSignedCents

/** Tabellarische Ziffern: Beträge und Prozente untereinander stehen bündig. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Ein Betrag in einer Zeile. Er bricht nie um, sein Euro-Zeichen hängt per geschütztem Leerzeichen an
 * der Zahl. Mit [autoShrink] wird er kleiner statt abgeschnitten, wenn die Breite nicht reicht
 * (große Schrift, schmale Spalte); dafür braucht er eine begrenzte Breite.
 */
@Composable
fun Betrag(
    cents: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    autoShrink: Boolean = false,
    mitVorzeichen: Boolean = false,
) {
    Text(
        text = if (mitVorzeichen) formatSignedCents(cents) else formatCents(cents),
        modifier = modifier,
        style = style.tabular(),
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        softWrap = false,
        maxLines = 1,
        autoSize = if (autoShrink) TextAutoSize.StepBased(minFontSize = MinSize, maxFontSize = style.fontSize, stepSize = 1.sp) else null,
    )
}

/**
 * Premium-Display-Betrag nach Google Health: gewichtige ganze Euro-Zahl mit dezent kleinerer,
 * leichterer Nachkomma- und Währungsstelle (`,75 €`) auf gemeinsamer Grundlinie. Bleibt ein
 * einzelner Textknoten für TalkBack, Tests und `TextAutoSize`.
 */
@Composable
fun HeroBetrag(
    cents: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.displaySmall,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    mitVorzeichen: Boolean = false,
) {
    val raw = if (mitVorzeichen) formatSignedCents(cents) else formatCents(cents)
    HeroBetragText(
        text = raw,
        modifier = modifier,
        style = style,
        color = color,
        textAlign = textAlign,
    )
}

/**
 * Formatiert einen fertigen Geldbetrag (`1.350,75 €`) mit ruhiger Nachkomma-/Währungsstelle auf
 * gemeinsamer Grundlinie; andere Werte (`0,5 Monate`, `5 %`) werden mit tabellarischen Ziffern
 * sauber dargestellt. Schrumpft automatisch bis [MinSize], damit bei großer Schrift nichts abgeschnitten wird.
 */
@Composable
fun HeroBetragText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.displaySmall,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
) {
    val baseColor = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } }
    val annotated = remember(text, baseColor) { buildHeroAnnotated(text, baseColor) }
    Text(
        text = annotated,
        modifier = modifier,
        style = style.tabular(),
        color = baseColor,
        textAlign = textAlign,
        softWrap = false,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = MinSize, maxFontSize = style.fontSize, stepSize = 1.sp),
    )
}

private fun buildHeroAnnotated(text: String, baseColor: Color): AnnotatedString {
    val suffixColor = baseColor.copy(alpha = 0.78f)
    val commaIndex = text.indexOf(',')
    if (commaIndex > 0 && text.endsWith("€")) {
        return buildAnnotatedString {
            append(text.substring(0, commaIndex))
            withStyle(SpanStyle(fontSize = 0.66.em, fontWeight = FontWeight.Medium, color = suffixColor)) {
                append(text.substring(commaIndex))
            }
        }
    }
    val spaceIndex = text.indexOf(' ')
    if (spaceIndex > 0 && !text.endsWith("€") && !text.endsWith("%")) {
        return buildAnnotatedString {
            append(text.substring(0, spaceIndex))
            withStyle(SpanStyle(fontSize = 0.68.em, fontWeight = FontWeight.Medium, color = suffixColor)) {
                append(text.substring(spaceIndex))
            }
        }
    }
    return AnnotatedString(text)
}

/**
 * Die große Zahl einer Ansicht. Sie schrumpft bis [MinSize], statt abgeschnitten zu werden, wenn die
 * Schrift groß eingestellt ist.
 */
@Composable
fun BetragGross(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = MaterialTheme.typography.displayMedium,
    minFontSize: androidx.compose.ui.unit.TextUnit = MinSize,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style.tabular(),
        color = color,
        softWrap = false,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = minFontSize, maxFontSize = style.fontSize, stepSize = 1.sp),
    )
}

private val MinSize = 12.sp
