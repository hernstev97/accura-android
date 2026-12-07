package app.kiumu.accura.screenshots

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.kiumu.accura.data.NotConnectedFinanceRepository
import app.kiumu.accura.data.ViewState
import app.kiumu.accura.data.kern.Fixtures
import app.kiumu.accura.data.kern.SpendingKern
import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.EditableAccount
import app.kiumu.accura.revolut.RevolutReaderController
import app.kiumu.accura.ui.screens.AusgabenScreen
import app.kiumu.accura.ui.screens.EinstellungenScreen
import app.kiumu.accura.ui.screens.TransactionEditSheet
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h760dp-xhdpi")
class AusgabenScreenshotTest {

    @get:Rule
    val rule = createComposeRule()

    private val today: LocalDate = LocalDate.of(2026, 8, 8)

    private fun sampleSpendingState(): ViewState<app.kiumu.accura.data.model.SpendingModel> =
        ViewState.Data(
            SpendingKern.buildSpending(
                SpendingKern.SpendingInput(
                    today = today,
                    selectedMonth = YearMonth.from(today),
                    transactions = Fixtures.liveSampleTransactions(today),
                    budgetItems = Fixtures.fixedTestInput().budgetItems,
                ),
            ),
        )

    private fun fakeRevolutReader(hasAccess: Boolean = true, enabled: Boolean = true) =
        object : RevolutReaderController {
            private val state = MutableStateFlow(enabled)
            override val readerEnabled: StateFlow<Boolean> = state
            override fun setReaderEnabled(enabled: Boolean) {
                state.value = enabled
            }
            override fun hasSystemAccess(): Boolean = hasAccess
            override fun openSystemListenerSettings() = Unit
        }

    @Test
    fun ausgabenHell() {
        val state = sampleSpendingState()
        rule.setContent {
            Aufnahme {
                AusgabenScreen(
                    state = state,
                    onRetry = {},
                    onAddTransaction = {},
                    onEditTransaction = {},
                    onConfirmDraft = { _, _, _ -> },
                    onDismissDraft = {},
                    onImportCsv = {},
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/ausgaben/hell.png", roborazziOptions = Toleranz)
    }

    @Test
    fun ausgabenDunkel() {
        val state = sampleSpendingState()
        rule.setContent {
            Aufnahme(dark = true) {
                AusgabenScreen(
                    state = state,
                    onRetry = {},
                    onAddTransaction = {},
                    onEditTransaction = {},
                    onConfirmDraft = { _, _, _ -> },
                    onDismissDraft = {},
                    onImportCsv = {},
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/ausgaben/dunkel.png", roborazziOptions = Toleranz)
    }

    @Test
    @Config(qualifiers = "w360dp-h3200dp-xhdpi")
    fun ausgabenLang() {
        val state = sampleSpendingState()
        rule.setContent {
            Aufnahme {
                AusgabenScreen(
                    state = state,
                    onRetry = {},
                    onAddTransaction = {},
                    onEditTransaction = {},
                    onConfirmDraft = { _, _, _ -> },
                    onDismissDraft = {},
                    onImportCsv = {},
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/ausgaben/lang.png", roborazziOptions = Toleranz)
    }

    @Test
    fun ausgabenGrosseSchrift() {
        val state = sampleSpendingState()
        rule.setContent {
            Aufnahme(fontScale = 2f) {
                AusgabenScreen(
                    state = state,
                    onRetry = {},
                    onAddTransaction = {},
                    onEditTransaction = {},
                    onConfirmDraft = { _, _, _ -> },
                    onDismissDraft = {},
                    onImportCsv = {},
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/ausgaben/grosse-schrift.png", roborazziOptions = Toleranz)
    }

    @Test
    fun ausgabenLeer() {
        rule.setContent {
            Aufnahme {
                AusgabenScreen(
                    state = ViewState.Empty,
                    onRetry = {},
                    onAddTransaction = {},
                    onOpenRevolutSettings = {},
                    onImportCsv = {},
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/ausgaben/leer.png", roborazziOptions = Toleranz)
    }

    @Test
    fun manuelleErfassungHell() {
        val accounts = listOf(
            EditableAccount("acc-1", "Alltagskonto", AccountKind.BANK, 1, true),
            EditableAccount("acc-2", "Bargeld", AccountKind.CASH, 2, true),
        )
        rule.setContent {
            Aufnahme {
                TransactionEditSheet(
                    existing = null,
                    accounts = accounts,
                    today = today,
                    repository = NotConnectedFinanceRepository,
                    onDismiss = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNode(isDialog()).captureRoboImage("$ReferenzOrdner/ausgaben/erfassung-hell.png", roborazziOptions = Toleranz)
    }

    @Test
    fun manuelleErfassungDunkel() {
        val accounts = listOf(
            EditableAccount("acc-1", "Alltagskonto", AccountKind.BANK, 1, true),
            EditableAccount("acc-2", "Bargeld", AccountKind.CASH, 2, true),
        )
        rule.setContent {
            Aufnahme(dark = true) {
                TransactionEditSheet(
                    existing = null,
                    accounts = accounts,
                    today = today,
                    repository = NotConnectedFinanceRepository,
                    onDismiss = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNode(isDialog()).captureRoboImage("$ReferenzOrdner/ausgaben/erfassung-dunkel.png", roborazziOptions = Toleranz)
    }

    @Test
    fun revolutEinstellungHell() {
        rule.setContent {
            Aufnahme {
                EinstellungenScreen(
                    today = today,
                    repository = NotConnectedFinanceRepository,
                    showDebugEntry = false,
                    onOpenSetup = {},
                    onOpenManage = {},
                    onOpenDebug = {},
                    onShowMessage = {},
                    revolutReader = fakeRevolutReader(hasAccess = true, enabled = true),
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/einstellungen/revolut-hell.png", roborazziOptions = Toleranz)
    }

    @Test
    fun revolutEinstellungDunkel() {
        rule.setContent {
            Aufnahme(dark = true) {
                EinstellungenScreen(
                    today = today,
                    repository = NotConnectedFinanceRepository,
                    showDebugEntry = false,
                    onOpenSetup = {},
                    onOpenManage = {},
                    onOpenDebug = {},
                    onShowMessage = {},
                    revolutReader = fakeRevolutReader(hasAccess = false, enabled = false),
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/einstellungen/revolut-dunkel.png", roborazziOptions = Toleranz)
    }

    private fun assertAccessible() {
        val min = with(Density(RuntimeEnvironment.getApplication())) { 48.dp.toPx() } - 0.5f
        val nodes = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue(nodes.isNotEmpty())
        nodes.forEach { node ->
            val name = (
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty()
                ).joinToString(" ")
            assertTrue("„$name“ ist ${node.size} px", node.size.height >= min && node.size.width >= min)
            assertTrue("Bedienelement ohne Namen", name.isNotBlank())
        }
    }

    private fun assertNoTextClip() {
        val texts = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue(texts.isNotEmpty())
        texts.forEach { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            layouts.forEach { layout ->
                val overflow = layout.didOverflowHeight ||
                    (0 until layout.lineCount).any { line -> layout.getLineRight(line) > layout.size.width + 1f || layout.getLineLeft(line) < -1f }
                assertTrue("Text abgeschnitten: ${layout.layoutInput.text}", !overflow)
            }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h3200dp-xhdpi")
    fun barrierefreiheitAusgabenKlickziele() {
        val state = sampleSpendingState()
        rule.setContent {
            Aufnahme(fontScale = 1f) {
                AusgabenScreen(
                    state = state,
                    onRetry = {},
                    onAddTransaction = {},
                    onEditTransaction = {},
                    onConfirmDraft = { _, _, _ -> },
                    onDismissDraft = {},
                    onImportCsv = {},
                )
            }
        }
        assertAccessible()
    }

    @Test
    @Config(qualifiers = "w360dp-h3200dp-xhdpi")
    fun barrierefreiheitAusgabenGrosseSchrift() {
        val state = sampleSpendingState()
        rule.setContent {
            Aufnahme(fontScale = 2f) {
                AusgabenScreen(
                    state = state,
                    onRetry = {},
                    onAddTransaction = {},
                    onEditTransaction = {},
                    onConfirmDraft = { _, _, _ -> },
                    onDismissDraft = {},
                    onImportCsv = {},
                )
            }
        }
        assertNoTextClip()
    }

    @Test
    @Config(qualifiers = "w360dp-h3200dp-xhdpi")
    fun barrierefreiheitRevolutEinstellungen() {
        rule.setContent {
            Aufnahme(fontScale = 1f) {
                EinstellungenScreen(
                    today = today,
                    repository = NotConnectedFinanceRepository,
                    showDebugEntry = false,
                    onOpenSetup = {},
                    onOpenManage = {},
                    onOpenDebug = {},
                    onShowMessage = {},
                    revolutReader = fakeRevolutReader(hasAccess = true, enabled = true),
                )
            }
        }
        assertAccessible()
    }
}
