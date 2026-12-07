package app.kiumu.accura

import android.content.Context
import app.kiumu.accura.auth.LocalAuthGateway
import app.kiumu.accura.data.local.AccuraDatabase
import app.kiumu.accura.data.local.LocalFinanceRepository
import app.kiumu.accura.reminder.AndroidDataAgeReminderController
import app.kiumu.accura.revolut.AndroidRevolutReaderController
import app.kiumu.accura.security.AndroidAppLockController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private class LocalDebugTools : DebugTools {
    private val state = MutableStateFlow(DebugScenario.STANDARD)
    override val scenario: StateFlow<DebugScenario> = state
    override val supportsScenarios: Boolean = false
    override fun select(scenario: DebugScenario) {
        state.value = scenario
    }
}

fun createAppGraph(context: Context): AppGraph {
    val db = AccuraDatabase.getInstance(context)
    return AppGraph(
        auth = LocalAuthGateway(),
        finance = LocalFinanceRepository(db, allowSampleData = true),
        debugTools = LocalDebugTools(),
        requireSecureWindow = false,
        revolutReader = AndroidRevolutReaderController(context),
        appLock = AndroidAppLockController(context),
        dataAgeReminder = AndroidDataAgeReminderController(context),
    )
}
