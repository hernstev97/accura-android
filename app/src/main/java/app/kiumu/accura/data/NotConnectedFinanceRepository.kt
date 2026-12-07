package app.kiumu.accura.data

import app.kiumu.accura.data.model.BudgetModel
import app.kiumu.accura.data.model.DebtScheduleModel
import app.kiumu.accura.data.model.DebtsModel
import app.kiumu.accura.data.model.EditableRecords
import app.kiumu.accura.data.model.HintsModel
import app.kiumu.accura.data.model.OverviewModel
import app.kiumu.accura.data.model.SpendingModel
import app.kiumu.accura.data.model.UpcomingModel
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Datenquelle für den Fall ohne lokales/entferntes Backend. Sie zeigt ehrlich „nicht verbunden“
 * und erfindet nichts.
 */
object NotConnectedFinanceRepository : FinanceRepository {
    private fun <T> notConnected(): Flow<ViewState<T>> = flowOf(ViewState.Error(ErrorKind.NOT_CONNECTED))

    override fun overview(today: LocalDate): Flow<ViewState<OverviewModel>> = notConnected()
    override fun budget(today: LocalDate): Flow<ViewState<BudgetModel>> = notConnected()
    override fun debts(today: LocalDate): Flow<ViewState<DebtsModel>> = notConnected()
    override fun upcoming(today: LocalDate): Flow<ViewState<UpcomingModel>> = notConnected()
    override fun hints(today: LocalDate): Flow<ViewState<HintsModel>> = notConnected()
    override fun spending(month: YearMonth, today: LocalDate): Flow<ViewState<SpendingModel>> = notConnected()
    override fun debtSchedule(debtId: String, today: LocalDate): Flow<ViewState<DebtScheduleModel?>> = notConnected()
    override fun records(): Flow<EditableRecords> = flowOf(EditableRecords())
}
