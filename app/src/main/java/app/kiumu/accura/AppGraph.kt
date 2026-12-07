package app.kiumu.accura

import android.content.Context
import app.kiumu.accura.auth.AuthGateway
import app.kiumu.accura.data.FinanceRepository
import app.kiumu.accura.reminder.DataAgeReminderController
import app.kiumu.accura.revolut.RevolutReaderController
import app.kiumu.accura.security.AppLockController
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.flow.StateFlow

/** Stevens Zeitzone. Der heutige Kalendertag wird immer hier bestimmt und dem Backend mitgegeben. */
val StevenZone: ZoneId = ZoneId.of("Europe/Berlin")

/** Szenarien der Fake-Datenquelle für den Debug-Build. */
enum class DebugScenario { STANDARD, LEER, NEGATIV, VERALTET, OHNE_GEHALTSTAG, OFFLINE_KOPIE, LADEN, FEHLER }

/** Reihenfolge für „Testdaten wechseln“: nur Szenarien mit Daten, damit Formen und Zahlen sichtbar umschalten. */
fun DebugScenario.nextWithData(): DebugScenario = when (this) {
    DebugScenario.STANDARD -> DebugScenario.VERALTET
    DebugScenario.VERALTET -> DebugScenario.NEGATIV
    DebugScenario.NEGATIV -> DebugScenario.OHNE_GEHALTSTAG
    else -> DebugScenario.STANDARD
}

/** Schalter, die es nur im Debug-Build gibt. */
interface DebugTools {
    val scenario: StateFlow<DebugScenario>
    val supportsScenarios: Boolean get() = true
    fun select(scenario: DebugScenario)
}

/**
 * Von Hand verdrahtete Abhängigkeiten (keine DI-Bibliothek in v1). Welche Implementierungen
 * dahinterstehen, entscheidet `createAppGraph` je Build-Typ: Debug und Release nutzen den lokalen
 * Modus (`LocalAuthGateway` + `LocalFinanceRepository`); im Release sind Beispieldaten deaktiviert
 * und `requireSecureWindow` setzt `FLAG_SECURE`.
 */
class AppGraph(
    val auth: AuthGateway,
    val finance: FinanceRepository,
    val clock: Clock = Clock.system(StevenZone),
    val debugTools: DebugTools? = null,
    val requireSecureWindow: Boolean = false,
    val revolutReader: RevolutReaderController? = null,
    val appLock: AppLockController? = null,
    val dataAgeReminder: DataAgeReminderController? = null,
)

