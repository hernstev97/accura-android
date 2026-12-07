package app.kiumu.accura

import android.content.Context
import app.kiumu.accura.auth.LocalAuthGateway
import app.kiumu.accura.data.local.AccuraDatabase
import app.kiumu.accura.data.local.LocalFinanceRepository

fun createAppGraph(context: Context): AppGraph {
    val db = AccuraDatabase.getInstance(context)
    return AppGraph(
        auth = LocalAuthGateway(),
        finance = LocalFinanceRepository(db, allowSampleData = false),
        requireSecureWindow = true,
    )
}
