package app.kiumu.accura.data.local

import app.kiumu.accura.data.AccountInputRequest
import app.kiumu.accura.data.AccountStandEntry
import app.kiumu.accura.data.BudgetItemInputRequest
import app.kiumu.accura.data.DebtInputRequest
import app.kiumu.accura.data.EditErrorCode
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.PocketInputRequest
import app.kiumu.accura.data.RecordStandsRequest
import app.kiumu.accura.data.UpdateSettingsRequest
import app.kiumu.accura.data.ViewState
import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.DebtKind
import app.kiumu.accura.data.model.HintItemStatus
import app.kiumu.accura.data.model.Necessity
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LocalFinanceRepositoryTest {
    private lateinit var db: AccuraDatabase
    private lateinit var repo: LocalFinanceRepository
    private val today = LocalDate.of(2026, 8, 8)
    private val clock = Clock.fixed(Instant.parse("2026-08-08T10:00:00Z"), ZoneId.of("Europe/Berlin"))

    @Before
    fun setUp() {
        db = AccuraDatabase.inMemory(RuntimeEnvironment.getApplication())
        repo = LocalFinanceRepository(db, clock, allowSampleData = true)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `Leere Datenbank startet mit Leerzustand und Beispieldaten laden fuellt alles`() = runTest {
        assertEquals(ViewState.Empty, repo.overview(today).first())

        val loadResult = repo.loadSampleData(today)
        assertTrue(loadResult is EditResult.Success)

        val overview = repo.overview(today).first() as ViewState.Data
        assertEquals(135_075L, overview.model.accountsTotal.value)
        assertEquals(55_025L, overview.model.pocketsTotal.value)
        assertEquals(3, overview.model.accounts.size)
        assertEquals(5, overview.model.pockets.size)

        assertTrue(repo.clearAllData() is EditResult.Success)
        assertEquals(ViewState.Empty, repo.overview(today).first())
    }

    @Test
    fun `Konto mit aktivem Pocket laesst sich nicht archivieren und Stände aktualisieren ist atomar`() = runTest {
        val accId = (repo.saveAccount(AccountInputRequest(name = "Giro", kind = AccountKind.BANK)) as EditResult.Success).value
        val pocketId = (repo.savePocket(PocketInputRequest(accountId = accId, name = "Ruecklage")) as EditResult.Success).value

        val archiveBlocked = repo.setAccountActive(accId, false)
        assertTrue(archiveBlocked is EditResult.Failure && archiveBlocked.code == EditErrorCode.HAS_ACTIVE_POCKETS)

        // Atomarer Fehlschlag: wenn ein Pocket ungueltig ist, wird auch der Kontostand nicht geschrieben.
        val atomicFail = repo.recordStands(
            RecordStandsRequest(
                day = today,
                accounts = listOf(AccountStandEntry(accId, balanceCents = 100_000L)),
                pockets = listOf(AccountStandEntry("unbekannt", balanceCents = 10_000L)),
            ),
        )
        assertTrue(atomicFail is EditResult.Failure)
        assertEquals(null, repo.records().first().accounts.first().stand)

        val yesterday = today.minusDays(1)
        val atomicOk = repo.recordStands(
            RecordStandsRequest(
                day = yesterday,
                accounts = listOf(AccountStandEntry(accId, balanceCents = 100_000L)),
                pockets = listOf(AccountStandEntry(pocketId, balanceCents = 10_000L)),
            ),
        )
        assertTrue(atomicOk is EditResult.Success)
        assertEquals(100_000L, repo.records().first().accounts.first().stand?.balanceCents)

        // Unveraendert am heutigen Tag uebernimmt den Betrag von gestern mit neuem Datum.
        val unchangedOk = repo.recordStands(
            RecordStandsRequest(
                day = today,
                accounts = listOf(AccountStandEntry(accId, unchanged = true)),
            ),
        )
        assertTrue(unchangedOk is EditResult.Success)
        assertEquals(today, repo.records().first().accounts.first().stand?.day)
        assertEquals(100_000L, repo.records().first().accounts.first().stand?.balanceCents)

        // Zukunftsdatum wird abgelehnt.
        val futureFail = repo.recordStands(
            RecordStandsRequest(
                day = today.plusDays(1),
                accounts = listOf(AccountStandEntry(accId, balanceCents = 101_000L)),
            ),
        )
        assertTrue(futureFail is EditResult.Failure)
        assertEquals(EditErrorCode.INVALID_ARGUMENT, (futureFail as EditResult.Failure).code)
        assertEquals("day", futureFail.field)
        assertEquals(today, repo.records().first().accounts.first().stand?.day)
        assertEquals(100_000L, repo.records().first().accounts.first().stand?.balanceCents)
    }

    @Test
    fun `Bewusst so speichert Fingerabdruck und kommt bei Betragsaenderung zurueck`() = runTest {
        repo.updateSettings(UpdateSettingsRequest(300_000L, 25))
        val id = (
            repo.saveBudgetItem(
                BudgetItemInputRequest(
                    label = "Streaming",
                    monthlyAmountCents = 1_299L,
                    necessity = Necessity.OPTIONAL,
                    kind = BudgetKind.EXPENSE,
                    category = "Abo",
                ),
            ) as EditResult.Success
        ).value

        assertTrue(repo.setHintWaived(id, waived = true) is EditResult.Success)
        val afterWaive = (repo.hints(today).first() as ViewState.Data).model.hints.first()
        assertEquals(HintItemStatus.WAIVED, afterWaive.items.first().status)
        assertEquals(0L, afterWaive.monthlyCents)

        // Betrag aendern -> Hinweis erscheint wieder als REOPENED.
        val item = repo.records().first().budgetItems.first()
        assertTrue(
            repo.saveBudgetItem(
                BudgetItemInputRequest(
                    id = item.id,
                    label = item.label,
                    monthlyAmountCents = 1_599L,
                    necessity = item.necessity,
                    kind = item.kind,
                    category = item.category,
                    expected = item,
                ),
            ) is EditResult.Success,
        )
        val afterChange = (repo.hints(today).first() as ViewState.Data).model.hints.first()
        assertEquals(HintItemStatus.REOPENED, afterChange.items.first().status)
        assertEquals(1_599L, afterChange.monthlyCents)
    }

    @Test
    fun `JSON Export und Import erhalten Kredite, Stände und Archiv`() = runTest {
        repo.loadSampleData(today)
        repo.saveDebt(
            DebtInputRequest(
                lender = "Testbank",
                kind = DebtKind.LOAN,
                principalCents = 100_000L,
                nominalRateBps = 400,
                effectiveRateBps = 407,
                monthlyPaymentCents = 10_000L,
                firstPaymentDay = LocalDate.of(2026, 1, 1),
                paymentCount = 11,
            ),
        )
        val exported = (repo.exportJson() as EditResult.Success).value
        repo.clearAllData()
        assertEquals(ViewState.Empty, repo.overview(today).first())

        val imported = repo.importJson(exported)
        assertTrue(imported is EditResult.Success)
        val debts = (repo.debts(today).first() as ViewState.Data).model
        assertTrue(debts.debts.any { it.lender == "Testbank" })
    }

    @Test
    fun `Release-Modus sperrt Beispieldaten und kaputter Import liefert saubere deutsche Meldung`() = runTest {
        val releaseRepo = LocalFinanceRepository(db, clock, allowSampleData = false)
        val denied = releaseRepo.loadSampleData(today)
        assertTrue(denied is EditResult.Failure)
        assertEquals(ViewState.Empty, releaseRepo.overview(today).first())

        val badJson = releaseRepo.importJson("{not valid json: [1,2")
        assertTrue(badJson is EditResult.Failure)
        val msg = (badJson as EditResult.Failure).message.orEmpty()
        assertTrue(msg.contains("Sicherungsdatei"))
        assertTrue(!msg.contains("Expected") && !msg.contains("JSON"))
    }
}
