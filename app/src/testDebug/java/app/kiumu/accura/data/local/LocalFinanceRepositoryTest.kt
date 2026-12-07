package app.kiumu.accura.data.local

import app.kiumu.accura.data.AccountInputRequest
import app.kiumu.accura.data.AccountStandEntry
import app.kiumu.accura.data.BudgetItemInputRequest
import app.kiumu.accura.data.ConfirmDraftRequest
import app.kiumu.accura.data.CsvImportItem
import app.kiumu.accura.data.CsvImportRequest
import app.kiumu.accura.data.DebtInputRequest
import app.kiumu.accura.data.EditErrorCode
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.PocketInputRequest
import app.kiumu.accura.data.RecordStandsRequest
import app.kiumu.accura.data.TransactionInputRequest
import app.kiumu.accura.data.UpdateSettingsRequest
import app.kiumu.accura.data.ViewState
import app.kiumu.accura.data.kern.RevolutNotificationParser
import app.kiumu.accura.data.kern.SpendingKern
import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.DebtKind
import app.kiumu.accura.data.model.HintItemStatus
import app.kiumu.accura.data.model.Necessity
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionStatus
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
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

    @Test
    fun `Revolut-Entwurf dedupliziert und gemerkte Haendler-Regel kategorisiert Folgebuchung`() = runTest {
        val parsed = RevolutNotificationParser.parse(
            title = "Kartenzahlung",
            text = "Du hast 14,50 € bei Bäcker Müller bezahlt",
            postTimeMillis = Instant.parse("2026-08-08T08:00:00Z").toEpochMilli(),
        )!!
        val first = repo.ingestRevolutDraft(parsed) as EditResult.Success
        assertTrue(first.value.inserted)
        val duplicate = repo.ingestRevolutDraft(parsed) as EditResult.Success
        assertTrue(!duplicate.value.inserted)

        val month = YearMonth.from(today)
        val initialSpending = (repo.spending(month, today).first() as ViewState.Data).model
        assertEquals(1, initialSpending.draftCount)
        assertEquals(SpendingKern.Categories.OTHER, initialSpending.drafts.single().category)

        val confirmRes = repo.confirmTransactionDraft(
            ConfirmDraftRequest(
                transactionId = initialSpending.drafts.single().id,
                category = SpendingKern.Categories.GROCERIES,
                saveMerchantRule = true,
            ),
        )
        assertTrue(confirmRes is EditResult.Success)

        val afterConfirm = (repo.spending(month, today).first() as ViewState.Data).model
        assertEquals(0, afterConfirm.draftCount)
        assertEquals(1_450L, afterConfirm.confirmedExpensesCents)
        assertEquals(1, repo.records().first().merchantRules.size)

        // Spaeterer Einkauf beim selben Haendler bekommt automatisch „Lebensmittel“ als Vorschlag
        val nextPush = RevolutNotificationParser.parse(
            title = "Kartenzahlung",
            text = "Du hast 6,20 € bei Bäcker Müller bezahlt",
            postTimeMillis = Instant.parse("2026-08-08T12:00:00Z").toEpochMilli(),
        )!!
        val nextIngest = repo.ingestRevolutDraft(nextPush) as EditResult.Success
        assertTrue(nextIngest.value.inserted)
        val withNewDraft = (repo.spending(month, today).first() as ViewState.Data).model
        assertEquals(SpendingKern.Categories.GROCERIES, withNewDraft.drafts.single().category)
    }

    @Test
    fun `JSON-Import akzeptiert v1-Altsicherung aus 0312 und v2-Sicherung mit Buchungen`() = runTest {
        val v1Json = """
            {
              "formatVersion": 1,
              "settings": {
                "monthlyIncomeCents": 280000,
                "salaryDay": 25,
                "homeTimeZone": "Europe/Berlin",
                "createdAt": 1700000000000
              },
              "accounts": [
                {
                  "id": "acc-v1",
                  "name": "Giro v1",
                  "kind": "bank",
                  "order": 1,
                  "active": true
                }
              ],
              "accountBalances": [
                {
                  "accountId": "acc-v1",
                  "day": "2026-08-08",
                  "balanceCents": 95000,
                  "recordedAt": 1700000000000
                }
              ],
              "pockets": [],
              "pocketBalances": [],
              "budgetItems": [],
              "debts": [],
              "debtBalances": [],
              "householdMembers": []
            }
        """.trimIndent()

        val v1Result = repo.importJson(v1Json)
        assertTrue(v1Result is EditResult.Success)
        val overviewAfterV1 = (repo.overview(today).first() as ViewState.Data).model
        assertEquals(95_000L, overviewAfterV1.accountsTotal.value)
        assertEquals(ViewState.Empty, repo.spending(YearMonth.from(today), today).first())

        // Jetzt v2-Buchung & Regel speichern, exportieren, loeschen, re-importieren
        val savedId = (
            repo.saveTransaction(
                TransactionInputRequest(
                    amountCents = 2_490L,
                    direction = TransactionDirection.EXPENSE,
                    merchant = "Biomarkt",
                    category = SpendingKern.Categories.GROCERIES,
                    day = today,
                    saveMerchantRule = true,
                ),
            ) as EditResult.Success
            ).value
        val v2Export = (repo.exportJson() as EditResult.Success).value
        repo.clearAllData()
        assertEquals(ViewState.Empty, repo.spending(YearMonth.from(today), today).first())

        val v2Import = repo.importJson(v2Export)
        assertTrue(v2Import is EditResult.Success)
        val spendingAfterV2 = (repo.spending(YearMonth.from(today), today).first() as ViewState.Data).model
        assertEquals(2_490L, spendingAfterV2.confirmedExpensesCents)
        assertEquals(savedId, spendingAfterV2.transactions.single().id)
        assertEquals(1, repo.records().first().merchantRules.size)
        assertEquals(TransactionStatus.CONFIRMED, spendingAfterV2.transactions.single().status)

        // Zukunftsdatum wird bei Buchung abgelehnt
        val futureTx = repo.saveTransaction(
            TransactionInputRequest(
                amountCents = 1_000L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Zukunft",
                category = SpendingKern.Categories.OTHER,
                day = today.plusDays(1),
            ),
        )
        assertTrue(futureTx is EditResult.Failure)
        assertEquals(EditErrorCode.INVALID_ARGUMENT, (futureTx as EditResult.Failure).code)
        assertEquals("day", futureTx.field)
    }

    @Test
    fun `Atomarer CSV-Import speichert Buchungen, dedupliziert Wiederholungen und merkt Regeln`() = runTest {
        val items = listOf(
            CsvImportItem(
                amountCents = 1_450L,
                direction = TransactionDirection.EXPENSE,
                merchant = "REWE Markt",
                category = SpendingKern.Categories.GROCERIES,
                day = today.minusDays(2),
                timestampMillis = 1_785_900_000_000L,
                dedupeHash = "csv:hash-1",
                status = TransactionStatus.CONFIRMED,
            ),
            CsvImportItem(
                amountCents = 4_900L,
                direction = TransactionDirection.EXPENSE,
                merchant = "Stadtwerke ÖPNV",
                category = SpendingKern.Categories.TRANSPORT,
                day = today.minusDays(1),
                timestampMillis = 1_786_000_000_000L,
                dedupeHash = "csv:hash-2",
                status = TransactionStatus.CONFIRMED,
            ),
        )

        val first = repo.importCsvTransactions(CsvImportRequest(items = items, saveMerchantRules = true)) as EditResult.Success
        assertEquals(2, first.value.insertedCount)
        assertEquals(0, first.value.skippedDuplicateCount)
        assertEquals(2, repo.records().first().merchantRules.size)

        // Wiederholter Import ueberspringt beide Dubletten atomar
        val second = repo.importCsvTransactions(CsvImportRequest(items = items)) as EditResult.Success
        assertEquals(0, second.value.insertedCount)
        assertEquals(2, second.value.skippedDuplicateCount)

        // Zukunftsdatum lehnt den gesamten Batch atomar ab
        val badBatch = repo.importCsvTransactions(
            CsvImportRequest(
                items = listOf(
                    CsvImportItem(
                        amountCents = 500L,
                        direction = TransactionDirection.EXPENSE,
                        merchant = "Gueltig",
                        category = SpendingKern.Categories.OTHER,
                        day = today,
                        timestampMillis = 1_786_100_000_000L,
                        dedupeHash = "csv:hash-valid",
                    ),
                    CsvImportItem(
                        amountCents = 500L,
                        direction = TransactionDirection.EXPENSE,
                        merchant = "Zukunft",
                        category = SpendingKern.Categories.OTHER,
                        day = today.plusDays(1),
                        timestampMillis = 1_786_200_000_000L,
                        dedupeHash = "csv:hash-future",
                    ),
                ),
            ),
        )
        assertTrue(badBatch is EditResult.Failure)
        assertEquals(2, repo.records().first().transactions.size)
    }
}
