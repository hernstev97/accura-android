package app.kiumu.accura.ui.katalog

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

private const val NavBarMaxFontScale = 1.3f

data class NavigationsZiel(
    val selected: Boolean,
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

/**
 * Expressive-Navigationsleiste im Bausteinkatalog. `@OptIn(ExperimentalMaterial3ExpressiveApi)`
 * bleibt dadurch auf `ui/theme` und `ui/katalog` beschränkt. Vier Beschriftungen in einer Zeile
 * skalieren bis 130 %, damit kein Name mitten im Wort bricht; der Seiteninhalt skaliert voll.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AccuraNavigationsleiste(
    ziele: List<NavigationsZiel>,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(NavBarMaxFontScale)),
    ) {
        ShortNavigationBar(modifier = modifier) {
            ziele.forEach { ziel ->
                ShortNavigationBarItem(
                    selected = ziel.selected,
                    onClick = ziel.onClick,
                    icon = { Icon(ziel.icon, contentDescription = null) },
                    label = { Text(ziel.label, maxLines = 1, softWrap = false) },
                )
            }
        }
    }
}
