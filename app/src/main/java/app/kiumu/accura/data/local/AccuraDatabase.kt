package app.kiumu.accura.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserSettingsEntity::class,
        AccountEntity::class,
        AccountBalanceEntity::class,
        PocketEntity::class,
        PocketBalanceEntity::class,
        BudgetItemEntity::class,
        DebtEntity::class,
        DebtBalanceEntity::class,
        HouseholdMemberEntity::class,
        TransactionEntity::class,
        MerchantRuleEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AccuraDatabase : RoomDatabase() {
    abstract fun dao(): AccuraDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transactions` (
                        `id` TEXT NOT NULL,
                        `amountCents` INTEGER NOT NULL,
                        `direction` TEXT NOT NULL,
                        `merchant` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `day` TEXT NOT NULL,
                        `timestampMillis` INTEGER NOT NULL,
                        `source` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `dedupeHash` TEXT NOT NULL,
                        `accountId` TEXT,
                        `note` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_day` ON `transactions` (`day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_status` ON `transactions` (`status`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_dedupeHash` ON `transactions` (`dedupeHash`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `merchant_rules` (
                        `merchantPattern` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `direction` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`merchantPattern`)
                    )
                    """.trimIndent(),
                )
            }
        }

        @Volatile
        private var instance: AccuraDatabase? = null

        fun getInstance(context: Context): AccuraDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AccuraDatabase::class.java,
                    "accura-local.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }

        fun inMemory(context: Context): AccuraDatabase =
            Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                AccuraDatabase::class.java,
            ).allowMainThreadQueries().build()
    }
}
