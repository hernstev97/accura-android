package app.kiumu.accura.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.kiumu.accura.MainActivity
import app.kiumu.accura.R
import app.kiumu.accura.StevenZone
import app.kiumu.accura.data.kern.Freshness
import app.kiumu.accura.data.local.AccuraDatabase
import app.kiumu.accura.data.local.LocalFinanceRepository
import app.kiumu.accura.data.ViewState
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

data class DataAgeReminderState(
    val enabled: Boolean,
    val thresholdDays: Int,
)

/**
 * Steuerung der optionalen, datensparsamen Datenalter-Erinnerung (ACC-48).
 */
interface DataAgeReminderController {
    val state: StateFlow<DataAgeReminderState>
    fun setEnabled(enabled: Boolean)
    fun setThresholdDays(days: Int)
}

/**
 * Reine, unit-testbare Entscheidungslogik für die Datenalter-Erinnerung.
 */
object DataAgeReminderEvaluator {
    val SUPPORTED_THRESHOLDS: List<Int> = listOf(7, 14)

    fun shouldNotify(
        oldestStandDay: LocalDate?,
        today: LocalDate,
        thresholdDays: Int,
        lastNotifiedDay: LocalDate?,
    ): Boolean {
        if (oldestStandDay == null || thresholdDays <= 0) return false
        if (lastNotifiedDay != null && !today.isAfter(lastNotifiedDay)) return false
        val ageDays = Freshness.ageInDays(oldestStandDay, today)
        return ageDays >= thresholdDays
    }
}

class AndroidDataAgeReminderController(context: Context) : DataAgeReminderController {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        DataAgeReminderState(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            thresholdDays = prefs.getInt(KEY_THRESHOLD_DAYS, DEFAULT_THRESHOLD_DAYS)
                .takeIf { it in DataAgeReminderEvaluator.SUPPORTED_THRESHOLDS }
                ?: DEFAULT_THRESHOLD_DAYS,
        ),
    )

    override val state: StateFlow<DataAgeReminderState> = _state.asStateFlow()

    override fun setEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, enabled) }
        _state.value = _state.value.copy(enabled = enabled)
        syncSchedule(enabled)
    }

    override fun setThresholdDays(days: Int) {
        val valid = if (days in DataAgeReminderEvaluator.SUPPORTED_THRESHOLDS) days else DEFAULT_THRESHOLD_DAYS
        prefs.edit { putInt(KEY_THRESHOLD_DAYS, valid) }
        _state.value = _state.value.copy(thresholdDays = valid)
        if (_state.value.enabled) {
            syncSchedule(true)
        }
    }

    private fun syncSchedule(enabled: Boolean) {
        val workManager = runCatching { WorkManager.getInstance(appContext) }.getOrNull() ?: return
        if (enabled) {
            val request = PeriodicWorkRequestBuilder<DataAgeReminderWorker>(1, TimeUnit.DAYS).build()
            workManager.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        } else {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID)
        }
    }

    companion object {
        internal const val PREFS_NAME = "accura_reminder_prefs"
        internal const val KEY_ENABLED = "data_age_reminder_enabled"
        internal const val KEY_THRESHOLD_DAYS = "data_age_reminder_threshold_days"
        internal const val KEY_LAST_NOTIFIED_DAY = "data_age_reminder_last_notified_day"
        internal const val DEFAULT_THRESHOLD_DAYS = 7
        internal const val UNIQUE_WORK_NAME = "accura_data_age_reminder"
        internal const val CHANNEL_ID = "accura_data_age_reminder"
        internal const val NOTIFICATION_ID = 4801

        fun hasNotificationPermission(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
    }
}

/**
 * Periodischer Hintergrund-Worker: prüft das älteste Stand-Datum und zeigt bei Überschreitung
 * eine einzige, streng datensparsame Benachrichtigung ohne Beträge, Kontonamen oder Zahlen.
 */
class DataAgeReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(
            AndroidDataAgeReminderController.PREFS_NAME,
            Context.MODE_PRIVATE,
        )
        if (!prefs.getBoolean(AndroidDataAgeReminderController.KEY_ENABLED, false)) {
            return Result.success()
        }
        if (!AndroidDataAgeReminderController.hasNotificationPermission(applicationContext)) {
            return Result.success()
        }

        val thresholdDays = prefs.getInt(
            AndroidDataAgeReminderController.KEY_THRESHOLD_DAYS,
            AndroidDataAgeReminderController.DEFAULT_THRESHOLD_DAYS,
        )
        val lastNotified = prefs.getString(AndroidDataAgeReminderController.KEY_LAST_NOTIFIED_DAY, null)
            ?.let { raw -> runCatching { LocalDate.parse(raw) }.getOrNull() }
        val today = ZonedDateTime.now(StevenZone).toLocalDate()

        val db = AccuraDatabase.getInstance(applicationContext)
        val repo = LocalFinanceRepository(db)
        val overviewState = repo.overview(today).first()
        val oldestDay = (overviewState as? ViewState.Data)?.model?.dataAge?.oldestDay

        if (DataAgeReminderEvaluator.shouldNotify(oldestDay, today, thresholdDays, lastNotified)) {
            postPrivacySafeNotification()
            prefs.edit {
                putString(AndroidDataAgeReminderController.KEY_LAST_NOTIFIED_DAY, today.toString())
            }
        }
        return Result.success()
    }

    private fun postPrivacySafeNotification() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (manager != null) {
            val channel = NotificationChannel(
                AndroidDataAgeReminderController.CHANNEL_ID,
                applicationContext.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = applicationContext.getString(R.string.reminder_channel_description)
            }
            manager.createNotificationChannel(channel)
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            AndroidDataAgeReminderController.NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(
            applicationContext,
            AndroidDataAgeReminderController.CHANNEL_ID,
        )
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(applicationContext.getString(R.string.reminder_notification_title))
            .setContentText(applicationContext.getString(R.string.reminder_notification_text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        if (canNotify) {
            try {
                NotificationManagerCompat.from(applicationContext)
                    .notify(AndroidDataAgeReminderController.NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // Berechtigung wurde zwischenzeitlich entzogen.
            }
        }
    }
}
