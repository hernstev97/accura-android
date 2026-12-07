package app.kiumu.accura.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccuraDao {

    @Query("SELECT * FROM user_settings WHERE id = :id LIMIT 1")
    fun observeSettings(id: String = UserSettingsEntity.SINGLETON_ID): Flow<UserSettingsEntity?>

    @Query("SELECT * FROM user_settings WHERE id = :id LIMIT 1")
    suspend fun getSettings(id: String = UserSettingsEntity.SINGLETON_ID): UserSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: UserSettingsEntity)

    @Query("SELECT * FROM accounts ORDER BY sortOrder ASC, id ASC")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY sortOrder ASC, id ASC")
    suspend fun getAccounts(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getAccount(id: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccounts(accounts: List<AccountEntity>)

    @Query("SELECT * FROM account_balances ORDER BY day DESC, recordedAtEpochMs DESC, id DESC")
    fun observeAccountBalances(): Flow<List<AccountBalanceEntity>>

    @Query("SELECT * FROM account_balances ORDER BY day ASC, recordedAtEpochMs ASC, id ASC")
    suspend fun getAccountBalances(): List<AccountBalanceEntity>

    @Query("SELECT * FROM account_balances WHERE accountId = :accountId ORDER BY day DESC, recordedAtEpochMs DESC, id DESC LIMIT 1")
    suspend fun getLatestAccountBalance(accountId: String): AccountBalanceEntity?

    @Query("SELECT * FROM account_balances WHERE accountId = :accountId AND day = :day LIMIT 1")
    suspend fun getAccountBalanceForDay(accountId: String, day: String): AccountBalanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccountBalance(balance: AccountBalanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccountBalances(balances: List<AccountBalanceEntity>)

    @Query("SELECT * FROM pockets ORDER BY sortOrder ASC, id ASC")
    fun observePockets(): Flow<List<PocketEntity>>

    @Query("SELECT * FROM pockets ORDER BY sortOrder ASC, id ASC")
    suspend fun getPockets(): List<PocketEntity>

    @Query("SELECT * FROM pockets WHERE id = :id LIMIT 1")
    suspend fun getPocket(id: String): PocketEntity?

    @Query("SELECT COUNT(*) FROM pockets WHERE accountId = :accountId AND active = 1")
    suspend fun countActivePocketsForAccount(accountId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPocket(pocket: PocketEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPockets(pockets: List<PocketEntity>)

    @Query("SELECT * FROM pocket_balances ORDER BY day DESC, recordedAtEpochMs DESC, id DESC")
    fun observePocketBalances(): Flow<List<PocketBalanceEntity>>

    @Query("SELECT * FROM pocket_balances ORDER BY day ASC, recordedAtEpochMs ASC, id ASC")
    suspend fun getPocketBalances(): List<PocketBalanceEntity>

    @Query("SELECT * FROM pocket_balances WHERE pocketId = :pocketId ORDER BY day DESC, recordedAtEpochMs DESC, id DESC LIMIT 1")
    suspend fun getLatestPocketBalance(pocketId: String): PocketBalanceEntity?

    @Query("SELECT * FROM pocket_balances WHERE pocketId = :pocketId AND day = :day LIMIT 1")
    suspend fun getPocketBalanceForDay(pocketId: String, day: String): PocketBalanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPocketBalance(balance: PocketBalanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPocketBalances(balances: List<PocketBalanceEntity>)

    @Query("SELECT * FROM budget_items ORDER BY sortOrder ASC, id ASC")
    fun observeBudgetItems(): Flow<List<BudgetItemEntity>>

    @Query("SELECT * FROM budget_items ORDER BY sortOrder ASC, id ASC")
    suspend fun getBudgetItems(): List<BudgetItemEntity>

    @Query("SELECT * FROM budget_items WHERE id = :id LIMIT 1")
    suspend fun getBudgetItem(id: String): BudgetItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudgetItem(item: BudgetItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgetItems(items: List<BudgetItemEntity>)

    @Update
    suspend fun updateBudgetItem(item: BudgetItemEntity)

    @Query("SELECT * FROM debts ORDER BY sortOrder ASC, id ASC")
    fun observeDebts(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts ORDER BY sortOrder ASC, id ASC")
    suspend fun getDebts(): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :id LIMIT 1")
    suspend fun getDebt(id: String): DebtEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebt(debt: DebtEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebts(debts: List<DebtEntity>)

    @Query("SELECT * FROM debt_balances ORDER BY day DESC, recordedAtEpochMs DESC, id DESC")
    fun observeDebtBalances(): Flow<List<DebtBalanceEntity>>

    @Query("SELECT * FROM debt_balances ORDER BY day ASC, recordedAtEpochMs ASC, id ASC")
    suspend fun getDebtBalances(): List<DebtBalanceEntity>

    @Query("SELECT * FROM debt_balances WHERE debtId = :debtId ORDER BY day DESC, recordedAtEpochMs DESC, id DESC LIMIT 1")
    suspend fun getLatestDebtBalance(debtId: String): DebtBalanceEntity?

    @Query("SELECT * FROM debt_balances WHERE debtId = :debtId AND day = :day LIMIT 1")
    suspend fun getDebtBalanceForDay(debtId: String, day: String): DebtBalanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebtBalance(balance: DebtBalanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebtBalances(balances: List<DebtBalanceEntity>)

    @Query("SELECT * FROM household_members ORDER BY id ASC")
    fun observeHouseholdMembers(): Flow<List<HouseholdMemberEntity>>

    @Query("SELECT * FROM household_members ORDER BY id ASC")
    suspend fun getHouseholdMembers(): List<HouseholdMemberEntity>

    @Query("SELECT * FROM household_members WHERE id = :id LIMIT 1")
    suspend fun getHouseholdMember(id: String): HouseholdMemberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHouseholdMember(member: HouseholdMemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHouseholdMembers(members: List<HouseholdMemberEntity>)

    @Query("SELECT * FROM transactions ORDER BY day DESC, timestampMillis DESC, id DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY day DESC, timestampMillis DESC, id DESC")
    suspend fun getTransactions(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransaction(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE dedupeHash = :dedupeHash LIMIT 1")
    suspend fun getTransactionByDedupeHash(dedupeHash: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactionIgnore(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(transactions: List<TransactionEntity>)

    @Query("SELECT * FROM merchant_rules ORDER BY merchantPattern ASC")
    fun observeMerchantRules(): Flow<List<MerchantRuleEntity>>

    @Query("SELECT * FROM merchant_rules ORDER BY merchantPattern ASC")
    suspend fun getMerchantRules(): List<MerchantRuleEntity>

    @Query("SELECT * FROM merchant_rules WHERE merchantPattern = :pattern LIMIT 1")
    suspend fun getMerchantRule(pattern: String): MerchantRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMerchantRule(rule: MerchantRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMerchantRules(rules: List<MerchantRuleEntity>)

    @Query("DELETE FROM merchant_rules WHERE merchantPattern = :pattern")
    suspend fun deleteMerchantRule(pattern: String)

    @Query("DELETE FROM user_settings")
    suspend fun clearSettings()

    @Query("DELETE FROM account_balances")
    suspend fun clearAccountBalances()

    @Query("DELETE FROM accounts")
    suspend fun clearAccounts()

    @Query("DELETE FROM pocket_balances")
    suspend fun clearPocketBalances()

    @Query("DELETE FROM pockets")
    suspend fun clearPockets()

    @Query("DELETE FROM budget_items")
    suspend fun clearBudgetItems()

    @Query("DELETE FROM debt_balances")
    suspend fun clearDebtBalances()

    @Query("DELETE FROM debts")
    suspend fun clearDebts()

    @Query("DELETE FROM household_members")
    suspend fun clearHouseholdMembers()

    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    @Query("DELETE FROM merchant_rules")
    suspend fun clearMerchantRules()

    @Transaction
    suspend fun clearAllData() {
        clearTransactions()
        clearMerchantRules()
        clearAccountBalances()
        clearPocketBalances()
        clearDebtBalances()
        clearPockets()
        clearAccounts()
        clearBudgetItems()
        clearDebts()
        clearHouseholdMembers()
        clearSettings()
    }

    @Transaction
    suspend fun replaceAllData(
        settings: UserSettingsEntity?,
        accounts: List<AccountEntity>,
        accountBalances: List<AccountBalanceEntity>,
        pockets: List<PocketEntity>,
        pocketBalances: List<PocketBalanceEntity>,
        budgetItems: List<BudgetItemEntity>,
        debts: List<DebtEntity>,
        debtBalances: List<DebtBalanceEntity>,
        householdMembers: List<HouseholdMemberEntity>,
        transactions: List<TransactionEntity> = emptyList(),
        merchantRules: List<MerchantRuleEntity> = emptyList(),
    ) {
        clearAllData()
        if (settings != null) upsertSettings(settings)
        if (accounts.isNotEmpty()) insertAccounts(accounts)
        if (accountBalances.isNotEmpty()) insertAccountBalances(accountBalances)
        if (pockets.isNotEmpty()) insertPockets(pockets)
        if (pocketBalances.isNotEmpty()) insertPocketBalances(pocketBalances)
        if (budgetItems.isNotEmpty()) insertBudgetItems(budgetItems)
        if (debts.isNotEmpty()) insertDebts(debts)
        if (debtBalances.isNotEmpty()) insertDebtBalances(debtBalances)
        if (householdMembers.isNotEmpty()) insertHouseholdMembers(householdMembers)
        if (transactions.isNotEmpty()) insertTransactions(transactions)
        if (merchantRules.isNotEmpty()) insertMerchantRules(merchantRules)
    }
}
