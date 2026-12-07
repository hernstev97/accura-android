package app.kiumu.accura.data

import app.kiumu.accura.data.kern.ParsedRevolutTransaction
import app.kiumu.accura.data.model.BudgetModel
import app.kiumu.accura.data.model.DebtScheduleModel
import app.kiumu.accura.data.model.DebtsModel
import app.kiumu.accura.data.model.EditableAccount
import app.kiumu.accura.data.model.EditableBudgetItem
import app.kiumu.accura.data.model.EditableDebt
import app.kiumu.accura.data.model.EditableHouseholdMember
import app.kiumu.accura.data.model.EditablePocket
import app.kiumu.accura.data.model.EditableRecords
import app.kiumu.accura.data.model.HintsModel
import app.kiumu.accura.data.model.OverviewModel
import app.kiumu.accura.data.model.SpendingModel
import app.kiumu.accura.data.model.TransactionStatus
import app.kiumu.accura.data.model.TransactionView
import app.kiumu.accura.data.model.UpcomingModel
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Die einzige Stelle, an der die App Finanzdaten bekommt und ändert. Im lokalen Modus steckt
 * dahinter die Room-Datenbank mit dem lokalen Rechenkern; später können hier Convex und ein
 * MCP-Backend ohne Umbau der Oberfläche andocken.
 *
 * Jede Abfrage bekommt den heutigen Kalendertag in Stevens Zeitzone. Die Flüsse schließen nie mit
 * einer Ausnahme ab, Fehler sind [ViewState.Error].
 */
interface FinanceRepository {
    val supportsEdits: Boolean get() = false

    fun overview(today: LocalDate): Flow<ViewState<OverviewModel>>
    fun budget(today: LocalDate): Flow<ViewState<BudgetModel>>
    fun debts(today: LocalDate): Flow<ViewState<DebtsModel>>
    fun upcoming(today: LocalDate): Flow<ViewState<UpcomingModel>>
    fun hints(today: LocalDate): Flow<ViewState<HintsModel>>
    fun spending(month: YearMonth, today: LocalDate): Flow<ViewState<SpendingModel>>
    fun debtSchedule(debtId: String, today: LocalDate): Flow<ViewState<DebtScheduleModel?>>
    fun records(): Flow<EditableRecords>

    suspend fun updateSettings(request: UpdateSettingsRequest): EditResult<Unit> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun saveAccount(request: AccountInputRequest): EditResult<String> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun setAccountActive(id: String, active: Boolean, expected: EditableAccount? = null): EditResult<Unit> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun savePocket(request: PocketInputRequest): EditResult<String> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun setPocketActive(id: String, active: Boolean, expected: EditablePocket? = null): EditResult<Unit> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun saveBudgetItem(request: BudgetItemInputRequest): EditResult<String> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun setBudgetItemActive(id: String, active: Boolean, expected: EditableBudgetItem? = null): EditResult<Unit> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun saveDebt(request: DebtInputRequest): EditResult<String> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun setDebtActive(id: String, active: Boolean, expected: EditableDebt? = null): EditResult<Unit> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun saveHouseholdMember(request: HouseholdMemberInputRequest): EditResult<String> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun setHouseholdMemberActive(
        id: String,
        active: Boolean,
        expected: EditableHouseholdMember? = null,
    ): EditResult<Unit> = EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun recordStands(request: RecordStandsRequest): EditResult<StandRecordSummary> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun setHintWaived(budgetItemId: String, waived: Boolean, expectedFingerprint: String? = null): EditResult<Unit> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun saveTransaction(request: TransactionInputRequest): EditResult<String> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun confirmTransactionDraft(request: ConfirmDraftRequest): EditResult<Unit> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun setTransactionStatus(
        id: String,
        status: TransactionStatus,
        expected: TransactionView? = null,
    ): EditResult<Unit> = EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun ingestRevolutDraft(parsed: ParsedRevolutTransaction): EditResult<RevolutIngestResult> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun importCsvTransactions(request: CsvImportRequest): EditResult<CsvImportSummary> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun exportJson(): EditResult<String> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun importJson(json: String): EditResult<Unit> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun loadSampleData(today: LocalDate): EditResult<Unit> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)

    suspend fun clearAllData(): EditResult<Unit> =
        EditResult.Failure(EditErrorCode.NOT_CONNECTED)
}

internal fun <T> Flow<T>.emptyWhenNotConnected(): Flow<ViewState<T>> = flowOf(ViewState.Error(ErrorKind.NOT_CONNECTED))
