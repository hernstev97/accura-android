package app.kiumu.accura.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    ],
    version = 1,
    exportSchema = false,
)
abstract class AccuraDatabase : RoomDatabase() {
    abstract fun dao(): AccuraDao

    companion object {
        @Volatile
        private var instance: AccuraDatabase? = null

        fun getInstance(context: Context): AccuraDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AccuraDatabase::class.java,
                    "accura-local.db",
                ).build().also { instance = it }
            }

        fun inMemory(context: Context): AccuraDatabase =
            Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                AccuraDatabase::class.java,
            ).allowMainThreadQueries().build()
    }
}
