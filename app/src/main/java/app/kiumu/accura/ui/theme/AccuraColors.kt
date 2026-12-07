package app.kiumu.accura.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/** Eine Farbrolle mit fester Bedeutung: Fläche, Text darauf, Akzent für Linien und Symbole. */
@Immutable
data class RoleColors(val container: Color, val onContainer: Color, val accent: Color)

/**
 * Farben mit fester Bedeutung, unabhängig von Dynamic Color und vom Hintergrundbild
 * (Design-Leitfaden, Abschnitt „Farbrollen“). Farbe trägt nie allein eine Information: Jede Rolle
 * steht immer mit Text oder Symbol.
 *
 * - [free]: Geld, das du ausgeben kannst
 * - [reserve]: Geld, das für etwas zurückliegt
 * - [attention]: eine Zahl ist alt, unvollständig oder überplant (ruhiges Bernstein, nie Rot)
 * - [debt]: Schulden, ruhig und klar in Schiefergrau
 */
@Immutable
data class AccuraColors(
    val free: RoleColors,
    val reserve: RoleColors,
    val attention: RoleColors,
    val debt: RoleColors,
)

val LightAccuraColors = AccuraColors(
    free = RoleColors(Color(0xFFD9F0DF), Color(0xFF0F351C), Color(0xFF1E6B3D)),
    reserve = RoleColors(Color(0xFFE3E7FA), Color(0xFF1B2354), Color(0xFF4858A8)),
    attention = RoleColors(Color(0xFFFFEDCF), Color(0xFF3B2200), Color(0xFF8F5200)),
    debt = RoleColors(Color(0xFFE4E7F0), Color(0xFF1D2230), Color(0xFF525D75)),
)

val DarkAccuraColors = AccuraColors(
    free = RoleColors(Color(0xFF163022), Color(0xFFCEEFD8), Color(0xFF7ED19C)),
    reserve = RoleColors(Color(0xFF202845), Color(0xFFDFE4FF), Color(0xFFABB9FF)),
    attention = RoleColors(Color(0xFF3A2A12), Color(0xFFFFE6BE), Color(0xFFF4B860)),
    debt = RoleColors(Color(0xFF232936), Color(0xFFE2E6F1), Color(0xFFADB7CC)),
)

/** Deckkraft des Akzents in der Füllung einer Anteil-Pille. */
const val FuellungDeckkraft = 0.3f

/**
 * Füllung einer Anteil-Pille: der Akzent der Rolle, abgeschwächt über der Spur. So bleibt Text in
 * „onSurface“ auf Füllung und Spur lesbar (KontrastTest), und die Füllung ist trotzdem kräftig.
 */
fun RoleColors.fuellung(spur: Color): Color = accent.copy(alpha = FuellungDeckkraft).compositeOver(spur)

val LocalAccuraColors = staticCompositionLocalOf { LightAccuraColors }
