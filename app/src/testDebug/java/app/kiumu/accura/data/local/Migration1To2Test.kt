package app.kiumu.accura.data.local

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class Migration1To2Test {

    private lateinit var dbFile: File
    private var migratedDb: AccuraDatabase? = null

    @Before
    fun setUp() {
        dbFile = File.createTempFile("accura-mig-1-2", ".db")
        dbFile.delete()
    }

    @After
    fun tearDown() {
        migratedDb?.close()
        dbFile.delete()
    }

    @Test
    fun `Migration 1 zu 2 behaelt Alt-Daten und legt transactions und merchant_rules an`() = runTest {
        // Exaktes Schema aus schemas/app.kiumu.accura.data.local.AccuraDatabase/1.json aufbauen
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { v1 ->
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `user_settings` (`id` TEXT NOT NULL, `homeTimeZone` TEXT NOT NULL, `monthlyIncomeCents` INTEGER, `salaryDay` INTEGER, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `accounts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `active` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `account_balances` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `accountId` TEXT NOT NULL, `day` TEXT NOT NULL, `balanceCents` INTEGER NOT NULL, `recordedAtEpochMs` INTEGER NOT NULL)",
            )
            v1.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_account_balances_accountId_day` ON `account_balances` (`accountId`, `day`)")
            v1.execSQL("CREATE INDEX IF NOT EXISTS `index_account_balances_day` ON `account_balances` (`day`)")
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `pockets` (`id` TEXT NOT NULL, `accountId` TEXT NOT NULL, `name` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `active` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            v1.execSQL("CREATE INDEX IF NOT EXISTS `index_pockets_accountId` ON `pockets` (`accountId`)")
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `pocket_balances` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pocketId` TEXT NOT NULL, `day` TEXT NOT NULL, `balanceCents` INTEGER NOT NULL, `recordedAtEpochMs` INTEGER NOT NULL)",
            )
            v1.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_pocket_balances_pocketId_day` ON `pocket_balances` (`pocketId`, `day`)")
            v1.execSQL("CREATE INDEX IF NOT EXISTS `index_pocket_balances_day` ON `pocket_balances` (`day`)")
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `budget_items` (`id` TEXT NOT NULL, `label` TEXT NOT NULL, `monthlyAmountCents` INTEGER NOT NULL, `necessity` TEXT NOT NULL, `kind` TEXT NOT NULL, `category` TEXT NOT NULL, `dueDay` INTEGER, `contractType` TEXT, `contractEndDay` TEXT, `noticePeriodDays` INTEGER, `noticePeriodMonths` INTEGER, `waivedHintAtEpochMs` INTEGER, `waivedHintFingerprint` TEXT, `note` TEXT, `sortOrder` INTEGER NOT NULL, `active` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `debts` (`id` TEXT NOT NULL, `lender` TEXT NOT NULL, `kind` TEXT NOT NULL, `principalCents` INTEGER NOT NULL, `nominalRateBps` INTEGER NOT NULL, `effectiveRateBps` INTEGER NOT NULL, `monthlyPaymentCents` INTEGER NOT NULL, `firstPaymentDay` TEXT NOT NULL, `paymentCount` INTEGER NOT NULL, `finalPaymentCents` INTEGER, `specialRepaymentYearlyCents` INTEGER, `note` TEXT, `sortOrder` INTEGER NOT NULL, `active` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `debt_balances` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `debtId` TEXT NOT NULL, `day` TEXT NOT NULL, `balanceCents` INTEGER NOT NULL, `payoffQuoteCents` INTEGER, `recordedAtEpochMs` INTEGER NOT NULL)",
            )
            v1.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_debt_balances_debtId_day` ON `debt_balances` (`debtId`, `day`)")
            v1.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_balances_day` ON `debt_balances` (`day`)")
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `household_members` (`id` TEXT NOT NULL, `label` TEXT NOT NULL, `dailyKcal` INTEGER NOT NULL, `active` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            v1.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            v1.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '21874980ac1c6f47f31fa5e1452ec1ad')")

            v1.execSQL("INSERT INTO user_settings VALUES ('local', 'Europe/Berlin', 300000, 25, 1786183200000)")
            v1.execSQL("INSERT INTO accounts VALUES ('acc-1', 'Alltagskonto', 'bank', 1, 1)")
            v1.execSQL("INSERT INTO account_balances (accountId, day, balanceCents, recordedAtEpochMs) VALUES ('acc-1', '2026-08-08', 120025, 1786183200000)")
            v1.execSQL("INSERT INTO budget_items VALUES ('b-1', 'Lebensmittel', 50000, 'essential', 'expense', 'Lebensmittel', 5, NULL, NULL, NULL, NULL, NULL, NULL, NULL, 1, 1)")
            v1.version = 1
        }

        val db = Room.databaseBuilder(
            RuntimeEnvironment.getApplication(),
            AccuraDatabase::class.java,
            dbFile.absolutePath,
        )
            .addMigrations(AccuraDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        migratedDb = db

        val dao = db.dao()
        val settings = dao.getSettings()
        assertNotNull(settings)
        assertEquals(300_000L, settings?.monthlyIncomeCents)
        assertEquals(1, dao.getAccounts().size)
        assertEquals("Alltagskonto", dao.getAccounts().single().name)
        assertEquals(120_025L, dao.getLatestAccountBalance("acc-1")?.balanceCents)
        assertEquals("Lebensmittel", dao.getBudgetItems().single().category)

        // Neue Tabellen funktionieren nach Migration inklusive Unique-Dedupe-Index
        val tx = TransactionEntity(
            id = "tx-1",
            amountCents = 1_450L,
            direction = "EXPENSE",
            merchant = "REWE",
            category = "Lebensmittel",
            day = "2026-08-08",
            timestampMillis = 1_786_183_200_000L,
            source = "REVOLUT_PUSH",
            status = "DRAFT",
            dedupeHash = "hash-1",
            accountId = "acc-1",
            note = null,
        )
        val firstRow = dao.insertTransactionIgnore(tx)
        val dupRow = dao.insertTransactionIgnore(tx.copy(id = "tx-2"))
        assertEquals(true, firstRow != -1L)
        assertEquals(-1L, dupRow)

        dao.upsertMerchantRule(MerchantRuleEntity("rewe", "Lebensmittel", "EXPENSE", 1_786_183_200_000L))
        assertEquals("Lebensmittel", dao.getMerchantRule("rewe")?.category)
    }
}
