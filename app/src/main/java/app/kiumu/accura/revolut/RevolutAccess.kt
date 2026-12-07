package app.kiumu.accura.revolut

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Steuerung und Systemstatus für den streng freiwilligen Revolut-Benachrichtigungs-Mitleser.
 */
interface RevolutReaderController {
    val readerEnabled: StateFlow<Boolean>
    fun setReaderEnabled(enabled: Boolean)
    fun hasSystemAccess(): Boolean
    fun openSystemListenerSettings()
}

class AndroidRevolutReaderController(private val context: Context) : RevolutReaderController {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _readerEnabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    override val readerEnabled: StateFlow<Boolean> = _readerEnabled.asStateFlow()

    override fun setReaderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _readerEnabled.value = enabled
    }

    override fun hasSystemAccess(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    override fun openSystemListenerSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    companion object {
        private const val PREFS_NAME = "accura_revolut_prefs"
        private const val KEY_ENABLED = "revolut_reader_enabled"

        fun isEnabled(context: Context): Boolean =
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false)
    }
}
