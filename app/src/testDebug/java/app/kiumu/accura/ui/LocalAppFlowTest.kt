package app.kiumu.accura.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.printToString
import app.kiumu.accura.AppGraph
import app.kiumu.accura.DebugScenario
import app.kiumu.accura.DebugTools
import app.kiumu.accura.auth.LocalAuthGateway
import app.kiumu.accura.data.AccountStandEntry
import app.kiumu.accura.data.DebtStandEntry
import app.kiumu.accura.data.RecordStandsRequest
import app.kiumu.accura.data.local.AccuraDatabase
import app.kiumu.accura.data.local.LocalFinanceRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * End-to-End-UI-Tests fuer den echten lokalen Modus (ohne Clerk-Schranke, mit Room-DB
 * und lokalem Rechenkern).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h760dp-xhdpi")
class LocalAppFlowTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var db: AccuraDatabase
    private lateinit var graph: AppGraph

    private val fixedClock = Clock.fixed(Instant.parse("2026-08-08T10:00:00Z"), ZoneId.of("Europe/Berlin"))
    private val localDebugTools = object : DebugTools {
        override val scenario: StateFlow<DebugScenario> = MutableStateFlow(DebugScenario.STANDARD)
        override val supportsScenarios: Boolean = false
        override fun select(scenario: DebugScenario) = Unit
    }

    private val dbRule = object : ExternalResource() {
        override fun before() {
            db = AccuraDatabase.inMemory(RuntimeEnvironment.getApplication())
            graph = AppGraph(
                auth = LocalAuthGateway(),
                finance = LocalFinanceRepository(db, fixedClock, allowSampleData = true),
                clock = fixedClock,
                debugTools = localDebugTools,
            )
        }

        override fun after() {
            db.close()
        }
    }

    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(dbRule).around(composeRule)

    private val rule get() = composeRule

    private fun start() = rule.setContent { AccuraApp(graph, dynamicColor = false) }

    private fun waitForText(text: String, substring: Boolean = false) {
        try {
            rule.waitUntil(5_000) {
                rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (t: Throwable) {
            val roots = runCatching {
                val all = rule.onAllNodes(SemanticsMatcher("root") { it.isRoot })
                val count = all.fetchSemanticsNodes().size
                (0 until count).joinToString("\n--- ROOT ---\n") { idx -> all[idx].printToString() }
            }.getOrElse { it.toString() }
            throw AssertionError("Timeout waiting for text '$text' (substring=$substring). Roots:\n$roots", t)
        }
    }

    private fun loadSampleViaSettings() {
        rule.onNodeWithContentDescription("Konto").performClick()
        rule.onNodeWithText("Einstellungen & Sicherung").performClick()
        rule.onNodeWithText("Anonyme Beispieldaten laden").performScrollTo().performClick()
        waitForText("Beispieldaten laden?")
        rule.onNodeWithText("Bestätigen").performClick()
        waitForText("Anonyme Beispieldaten geladen.")
        rule.onNodeWithContentDescription("Zurück").performClick()
        rule.mainClock.advanceTimeBy(4_500)
        rule.waitForIdle()
    }

    @Test
    fun `Lokaler Modus startet direkt ohne Anmeldung im Leerzustand`() {
        start()
        waitForText("Noch nichts erfasst")
        rule.onNodeWithText("Erste Stände eintragen").assertExists()
    }

    @Test
    fun `Beispieldaten laden fuellt alle Ansichten und Einspar-Hinweise mit Bewusst so`() {
        start()
        loadSampleViaSettings()

        waitForText("1.350,75\u00A0€")

        // Einspar-Hinweise oeffnen und einen Posten mit „Bewusst so“ quittieren
        rule.onNodeWithContentDescription("Einspar-Hinweise").performClick()
        waitForText("Abos und Verträge")
        rule.onAllNodes(hasClickAction() and hasText("Bewusst so"))[1].performScrollTo().performClick()
        waitForText("Bewusst so ausgeblendet", substring = true)
    }

    @Test
    fun `Staende aktualisieren durchlaeuft aktiven Bestand und speichert atomar`() {
        start()
        loadSampleViaSettings()
        waitForText("Stände aktualisieren")
        rule.onNode(hasClickAction() and hasText("Stände aktualisieren")).performClick()
        waitForText("Alltagskonto")
        // 3 Konten + 5 Pockets mit „Stimmt noch (Unverändert)“, dann 3 Kredite ueberspringen
        repeat(8) {
            rule.onNode(hasClickAction() and hasText("Stimmt noch (Unverändert)")).performScrollTo().performClick()
        }
        repeat(3) {
            rule.onNode(hasClickAction() and hasText("Überspringen")).performScrollTo().performClick()
        }
        waitForText("Alle Stände speichern")
        rule.onNode(hasClickAction() and hasText("Alle Stände speichern")).performScrollTo().performClick()
        waitForText("8 Stände aktualisiert")
    }

    @Test
    fun `Schulden zeigt Tilgungsplan eines Kredits`() {
        start()
        loadSampleViaSettings()
        rule.onNode(hasClickAction() and hasText("Schulden")).performClick()
        waitForText("Dein Weg auf null")
        rule.onNode(hasClickAction() and hasText("Ratenkredit")).performScrollTo().performClick()
        waitForText("Tilgungsplan ansehen")
        rule.onNode(hasClickAction() and hasText("Tilgungsplan ansehen")).performScrollTo().performClick()
        waitForText("Tilgungsplan · Ratenkredit")
    }

    @Test
    fun `Release ohne DebugTools blendet Beispieldaten in Einstellungen aus`() {
        val releaseGraph = AppGraph(
            auth = LocalAuthGateway(),
            finance = LocalFinanceRepository(db, fixedClock, allowSampleData = false),
            clock = fixedClock,
            debugTools = null,
            requireSecureWindow = true,
        )
        rule.setContent { AccuraApp(releaseGraph, dynamicColor = false) }
        rule.onNodeWithContentDescription("Konto").performClick()
        rule.onNodeWithText("Einstellungen & Sicherung").performClick()
        waitForText("Lokaler Modus")
        assertEquals(0, rule.onAllNodes(hasText("Anonyme Beispieldaten laden")).fetchSemanticsNodes().size)
    }

    @Test
    fun `Bearbeiten ohne Stand-Aenderung erhaelt altes Datum und Kredit-Abloesequote`() {
        start()
        loadSampleViaSettings()
        val oldDay = LocalDate.of(2026, 8, 6)
        runBlocking {
            graph.finance.recordStands(
                RecordStandsRequest(
                    day = oldDay,
                    accounts = listOf(AccountStandEntry("cash-box", balanceCents = 3_000L)),
                    debts = listOf(DebtStandEntry("primary-loan", balanceCents = 852_500L, payoffQuoteCents = 860_000L)),
                ),
            )
        }
        rule.onNodeWithContentDescription("Konto").performClick()
        rule.onNodeWithText("Daten verwalten").performClick()
        waitForText("Bargeld")
        rule.onNode(hasClickAction() and hasText("Bargeld")).performScrollTo().performClick()
        waitForText("Name des Kontos")
        rule.onNode(hasSetTextAction() and hasText("Name des Kontos")).performTextReplacement("Geldbörse")
        rule.onNode(hasClickAction() and hasText("Speichern")).performScrollTo().performClick()
        waitForText("Geldbörse")

        val updatedAccount = runBlocking {
            graph.finance.records().first().accounts.first { it.id == "cash-box" }
        }
        assertEquals("Geldbörse", updatedAccount.name)
        assertEquals(oldDay, updatedAccount.stand?.day)

        rule.onNode(hasClickAction() and hasText("Ratenkredit")).performScrollTo().performClick()
        waitForText("Kreditgeber / Bezeichnung")
        rule.onNode(hasSetTextAction() and hasText("Kreditgeber / Bezeichnung")).performTextReplacement("Ratenkredit Plus")
        rule.onNode(hasClickAction() and hasText("Speichern")).performScrollTo().performClick()
        waitForText("Ratenkredit Plus")

        val updatedDebt = runBlocking {
            graph.finance.records().first().debts.first { it.id == "primary-loan" }
        }
        assertEquals("Ratenkredit Plus", updatedDebt.lender)
        assertEquals(860_000L, updatedDebt.stand?.payoffQuoteCents)
    }
}
