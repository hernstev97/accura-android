package app.kiumu.accura.screenshots

import androidx.compose.ui.semantics.SemanticsActions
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
import app.kiumu.accura.data.kern.CsvTransactionParser
import app.kiumu.accura.data.kern.Fixtures
import app.kiumu.accura.data.kern.SpendingKern
import app.kiumu.accura.data.kern.ViewsKern
import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.EditableAccount
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionSource
import app.kiumu.accura.data.model.TransactionStatus
import app.kiumu.accura.reminder.DataAgeReminderController
import app.kiumu.accura.reminder.DataAgeReminderState
import app.kiumu.accura.revolut.RevolutReaderController
import app.kiumu.accura.security.AppLockTimeout
import app.kiumu.accura.security.DefaultAppLockController
import app.kiumu.accura.security.InMemoryAppLockStorage
import app.kiumu.accura.ui.screens.CsvImportSheet
import app.kiumu.accura.ui.screens.EinstellungenScreen
import app.kiumu.accura.ui.screens.OverviewScreen
import app.kiumu.accura.ui.screens.SperrScreen
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import java.time.ZoneId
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
class SchutzUndAnalyseScreenshotTest {

    @get:Rule
    val rule = createComposeRule()

    private val today: LocalDate = LocalDate.of(2026, 8, 8)

    private fun fakeAppLock(enabled: Boolean = true, timeout: AppLockTimeout = AppLockTimeout.ONE_MINUTE) =
        DefaultAppLockController(
            storage = InMemoryAppLockStorage(enabled = enabled, timeout = timeout),
            nowElapsedMs = { 0L },
            checkDeviceAuthAvailable = { true },
        ).apply { onUnlockSucceeded() }

    private fun fakeReminder(enabled: Boolean = true, days: Int = 7) = object : DataAgeReminderController {
        private val flow = MutableStateFlow(DataAgeReminderState(enabled = enabled, thresholdDays = days))
        override val state: StateFlow<DataAgeReminderState> = flow
        override fun setEnabled(enabled: Boolean) {
            flow.value = flow.value.copy(enabled = enabled)
        }
        override fun setThresholdDays(days: Int) {
            flow.value = flow.value.copy(thresholdDays = days)
        }
    }

    private fun fakeRevolutReader() = object : RevolutReaderController {
        private val flow = MutableStateFlow(true)
        override val readerEnabled: StateFlow<Boolean> = flow
        override fun setReaderEnabled(enabled: Boolean) {
            flow.value = enabled
        }
        override fun hasSystemAccess(): Boolean = true
        override fun openSystemListenerSettings() = Unit
    }

    private fun sampleCsvParseResult() = CsvTransactionParser.parseText(
        text = """
            Type,Product,Started Date,Completed Date,Description,Amount,Fee,Currency,State,Balance
            CARD_PAYMENT,Current,2026-08-06 14:10:00,2026-08-06 14:15:00,REWE Markt,-32.40,0.00,EUR,COMPLETED,1167.60
            CARD_PAYMENT,Current,2026-08-05 17:00:00,2026-08-05 17:02:00,Edeka Center,-112.80,0.00,EUR,COMPLETED,1200.00
            TRANSFER,Current,2026-08-04 09:00:00,2026-08-04 09:05:00,Person A,45.00,0.00,EUR,COMPLETED,1312.80
            CARD_PAYMENT,Current,2026-08-03 10:00:00,,Stornierter Kauf,-9.99,0.00,EUR,REVERTED,1267.80
            CARD_PAYMENT,Current,2026-08-02 11:00:00,2026-08-02 11:02:00,London Coffee,-4.20,0.00,GBP,COMPLETED,1267.80
        """.trimIndent(),
        existingTransactions = listOf(
            SpendingKern.TransactionInput(
                id = "existing-edeka",
                amountCents = 11_280L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Edeka",
                category = SpendingKern.Categories.GROCERIES,
                day = LocalDate.of(2026, 8, 6),
                timestampMillis = 1_786_000_000_000L,
                source = TransactionSource.REVOLUT_PUSH,
                status = TransactionStatus.CONFIRMED,
                dedupeHash = "revolut-edeka-1",
            ),
        ),
        merchantRules = listOf(
            SpendingKern.MerchantRuleInput("rewe", SpendingKern.Categories.GROCERIES, TransactionDirection.EXPENSE, 1L),
            SpendingKern.MerchantRuleInput("edeka", SpendingKern.Categories.GROCERIES, TransactionDirection.EXPENSE, 2L),
        ),
        zoneId = ZoneId.of("Europe/Berlin"),
    )

    private fun sampleAccounts() = listOf(
        EditableAccount("acc-1", "Alltagskonto", AccountKind.BANK, 1, true),
        EditableAccount("acc-2", "Reise-Wallet", AccountKind.WALLET, 2, true),
    )

    @Test
    fun sperreHell() {
        rule.setContent {
            Aufnahme {
                SperrScreen(onUnlock = {})
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/sperre/hell.png", roborazziOptions = Toleranz)
    }

    @Test
    fun sperreDunkel() {
        rule.setContent {
            Aufnahme(dark = true) {
                SperrScreen(onUnlock = {})
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/sperre/dunkel.png", roborazziOptions = Toleranz)
    }

    @Test
    fun sperreGrosseSchrift() {
        rule.setContent {
            Aufnahme(fontScale = 2f) {
                SperrScreen(
                    onUnlock = {},
                    errorMessage = "Entsperren abgebrochen. Tippe auf „Entsperren“, um es erneut zu versuchen.",
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/sperre/grosse-schrift.png", roborazziOptions = Toleranz)
    }

    @Test
    @Config(qualifiers = "w360dp-h1900dp-xhdpi")
    fun einstellungenSchutzBackupHell() {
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
                    revolutReader = fakeRevolutReader(),
                    appLock = fakeAppLock(enabled = true, timeout = AppLockTimeout.ONE_MINUTE),
                    dataAgeReminder = fakeReminder(enabled = true, days = 7),
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/einstellungen/schutz-backup-hell.png", roborazziOptions = Toleranz)
    }

    @Test
    @Config(qualifiers = "w360dp-h1900dp-xhdpi")
    fun einstellungenSchutzBackupDunkel() {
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
                    revolutReader = fakeRevolutReader(),
                    appLock = fakeAppLock(enabled = true, timeout = AppLockTimeout.FIVE_MINUTES),
                    dataAgeReminder = fakeReminder(enabled = true, days = 14),
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/einstellungen/schutz-backup-dunkel.png", roborazziOptions = Toleranz)
    }

    @Test
    @Config(qualifiers = "w360dp-h1500dp-xhdpi")
    fun uebersichtWochenrahmenHell() {
        val overview = ViewsKern.buildOverview(Fixtures.fixedTestInput())
        rule.setContent {
            Aufnahme {
                OverviewScreen(
                    state = ViewState.Data(overview),
                    onRetry = {},
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/uebersicht/wochenrahmen-hell.png", roborazziOptions = Toleranz)
    }

    @Test
    @Config(qualifiers = "w360dp-h1500dp-xhdpi")
    fun uebersichtWochenrahmenDunkel() {
        val overview = ViewsKern.buildOverview(Fixtures.fixedTestInput())
        rule.setContent {
            Aufnahme(dark = true) {
                OverviewScreen(
                    state = ViewState.Data(overview),
                    onRetry = {},
                )
            }
        }
        rule.onRoot().captureRoboImage("$ReferenzOrdner/uebersicht/wochenrahmen-dunkel.png", roborazziOptions = Toleranz)
    }

    @Test
    @Config(qualifiers = "w360dp-h1100dp-xhdpi")
    fun csvImportHell() {
        val parsed = sampleCsvParseResult()
        rule.setContent {
            Aufnahme {
                CsvImportSheet(
                    parseResult = parsed,
                    accounts = sampleAccounts(),
                    today = today,
                    repository = NotConnectedFinanceRepository,
                    onDismiss = {},
                    onImported = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNode(isDialog()).captureRoboImage("$ReferenzOrdner/ausgaben/csv-import-hell.png", roborazziOptions = Toleranz)
    }

    @Test
    @Config(qualifiers = "w360dp-h1100dp-xhdpi")
    fun csvImportDunkel() {
        val parsed = sampleCsvParseResult()
        rule.setContent {
            Aufnahme(dark = true) {
                CsvImportSheet(
                    parseResult = parsed,
                    accounts = sampleAccounts(),
                    today = today,
                    repository = NotConnectedFinanceRepository,
                    onDismiss = {},
                    onImported = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNode(isDialog()).captureRoboImage("$ReferenzOrdner/ausgaben/csv-import-dunkel.png", roborazziOptions = Toleranz)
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
    @Config(qualifiers = "w360dp-h1200dp-xhdpi")
    fun barrierefreiheitSperreUndGrosseSchrift() {
        rule.setContent {
            Aufnahme(fontScale = 2f) {
                SperrScreen(
                    onUnlock = {},
                    errorMessage = "Entsperren abgebrochen.",
                )
            }
        }
        assertAccessible()
        assertNoTextClip()
    }

    @Test
    @Config(qualifiers = "w360dp-h3200dp-xhdpi")
    fun barrierefreiheitEinstellungenSchutzUndBackup() {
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
                    revolutReader = fakeRevolutReader(),
                    appLock = fakeAppLock(enabled = true, timeout = AppLockTimeout.ONE_MINUTE),
                    dataAgeReminder = fakeReminder(enabled = true, days = 7),
                )
            }
        }
        assertAccessible()
    }

    @Test
    @Config(qualifiers = "w360dp-h3200dp-xhdpi")
    fun barrierefreiheitUebersichtWochenrahmenGrosseSchrift() {
        val overview = ViewsKern.buildOverview(Fixtures.fixedTestInput())
        rule.setContent {
            Aufnahme(fontScale = 2f) {
                OverviewScreen(
                    state = ViewState.Data(overview),
                    onRetry = {},
                )
            }
        }
        assertAccessible()
        assertNoTextClip()
    }
}
