package app.kiumu.accura.security

import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Sperr-Timeout nach Verlassen der App in den Hintergrund.
 */
enum class AppLockTimeout(val storageKey: String, val durationMs: Long) {
    IMMEDIATE("immediate", 0L),
    ONE_MINUTE("one_minute", 60_000L),
    FIVE_MINUTES("five_minutes", 300_000L),
    ;

    companion object {
        fun fromStorageKey(raw: String?): AppLockTimeout =
            entries.firstOrNull { it.storageKey == raw } ?: IMMEDIATE
    }
}

/**
 * Zustand der Biometrie-/Geräte-PIN-Sperre.
 */
data class AppLockState(
    val enabled: Boolean,
    val timeout: AppLockTimeout,
    val locked: Boolean,
    val deviceAuthAvailable: Boolean,
)

/**
 * Entkoppelte, unit-testbare Steuerung der App-Sperre.
 */
interface AppLockController {
    val state: StateFlow<AppLockState>
    fun setEnabled(enabled: Boolean)
    fun setTimeout(timeout: AppLockTimeout)
    fun onAppBackgrounded()
    fun onAppForegrounded()
    fun onUnlockSucceeded()
    fun lockNow()
    fun refreshAvailability()
}

/**
 * Persistenz-Abstraktion für Sperreinstellungen (Preferences im Betrieb, In-Memory in Tests).
 */
interface AppLockStorage {
    fun isEnabled(): Boolean
    fun setEnabled(enabled: Boolean)
    fun getTimeout(): AppLockTimeout
    fun setTimeout(timeout: AppLockTimeout)
}

class InMemoryAppLockStorage(
    private var enabled: Boolean = false,
    private var timeout: AppLockTimeout = AppLockTimeout.IMMEDIATE,
) : AppLockStorage {
    override fun isEnabled(): Boolean = enabled
    override fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
    }
    override fun getTimeout(): AppLockTimeout = timeout
    override fun setTimeout(timeout: AppLockTimeout) {
        this.timeout = timeout
    }
}

/**
 * Kern-Implementierung der App-Sperre: beim Kaltstart sofort gesperrt, wenn aktiviert;
 * sperrt nach Ablauf des konfigurierten Hintergrund-Timeouts.
 */
class DefaultAppLockController(
    private val storage: AppLockStorage,
    private val nowElapsedMs: () -> Long,
    private val checkDeviceAuthAvailable: () -> Boolean,
) : AppLockController {

    private var backgroundedAtMs: Long? = null

    private val _state: MutableStateFlow<AppLockState> = run {
        val enabled = storage.isEnabled()
        val timeout = storage.getTimeout()
        val authAvailable = checkDeviceAuthAvailable()
        MutableStateFlow(
            AppLockState(
                enabled = enabled,
                timeout = timeout,
                locked = enabled && authAvailable,
                deviceAuthAvailable = authAvailable,
            ),
        )
    }

    override val state: StateFlow<AppLockState> = _state.asStateFlow()

    override fun setEnabled(enabled: Boolean) {
        val authAvailable = checkDeviceAuthAvailable()
        if (enabled && !authAvailable) {
            _state.value = _state.value.copy(deviceAuthAvailable = false)
            return
        }
        storage.setEnabled(enabled)
        if (!enabled) {
            backgroundedAtMs = null
        }
        _state.value = _state.value.copy(
            enabled = enabled,
            locked = if (!enabled) false else _state.value.locked,
            deviceAuthAvailable = authAvailable,
        )
    }

    override fun setTimeout(timeout: AppLockTimeout) {
        storage.setTimeout(timeout)
        _state.value = _state.value.copy(timeout = timeout)
    }

    override fun onAppBackgrounded() {
        val current = _state.value
        if (!current.enabled) {
            backgroundedAtMs = null
            return
        }
        backgroundedAtMs = nowElapsedMs()
        if (current.timeout == AppLockTimeout.IMMEDIATE && checkDeviceAuthAvailable()) {
            _state.value = current.copy(locked = true, deviceAuthAvailable = true)
        }
    }

    override fun onAppForegrounded() {
        val authAvailable = checkDeviceAuthAvailable()
        val current = _state.value
        if (!current.enabled || !authAvailable) {
            backgroundedAtMs = null
            _state.value = current.copy(
                locked = false,
                deviceAuthAvailable = authAvailable,
            )
            return
        }
        val bgAt = backgroundedAtMs
        backgroundedAtMs = null
        val shouldLock = if (current.locked) {
            true
        } else if (bgAt != null) {
            val elapsed = nowElapsedMs() - bgAt
            elapsed < 0L || elapsed >= current.timeout.durationMs
        } else {
            false
        }
        _state.value = current.copy(
            locked = shouldLock,
            deviceAuthAvailable = true,
        )
    }

    override fun onUnlockSucceeded() {
        backgroundedAtMs = null
        _state.value = _state.value.copy(locked = false)
    }

    override fun lockNow() {
        val authAvailable = checkDeviceAuthAvailable()
        val current = _state.value
        if (current.enabled && authAvailable) {
            backgroundedAtMs = null
            _state.value = current.copy(locked = true, deviceAuthAvailable = true)
        }
    }

    override fun refreshAvailability() {
        val authAvailable = checkDeviceAuthAvailable()
        val current = _state.value
        _state.value = current.copy(
            deviceAuthAvailable = authAvailable,
            locked = current.locked && authAvailable,
        )
    }
}

class AndroidAppLockController(context: Context) : AppLockController {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val delegate = DefaultAppLockController(
        storage = object : AppLockStorage {
            override fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)
            override fun setEnabled(enabled: Boolean) {
                prefs.edit { putBoolean(KEY_ENABLED, enabled) }
            }
            override fun getTimeout(): AppLockTimeout =
                AppLockTimeout.fromStorageKey(prefs.getString(KEY_TIMEOUT, null))
            override fun setTimeout(timeout: AppLockTimeout) {
                prefs.edit { putString(KEY_TIMEOUT, timeout.storageKey) }
            }
        },
        nowElapsedMs = SystemClock::elapsedRealtime,
        checkDeviceAuthAvailable = {
            BiometricManager.from(appContext).canAuthenticate(ALLOWED_AUTHENTICATORS) ==
                BiometricManager.BIOMETRIC_SUCCESS
        },
    )

    override val state: StateFlow<AppLockState> = delegate.state
    override fun setEnabled(enabled: Boolean) = delegate.setEnabled(enabled)
    override fun setTimeout(timeout: AppLockTimeout) = delegate.setTimeout(timeout)
    override fun onAppBackgrounded() = delegate.onAppBackgrounded()
    override fun onAppForegrounded() = delegate.onAppForegrounded()
    override fun onUnlockSucceeded() = delegate.onUnlockSucceeded()
    override fun lockNow() = delegate.lockNow()
    override fun refreshAvailability() = delegate.refreshAvailability()

    companion object {
        private const val PREFS_NAME = "accura_app_lock_prefs"
        private const val KEY_ENABLED = "app_lock_enabled"
        private const val KEY_TIMEOUT = "app_lock_timeout"

        const val ALLOWED_AUTHENTICATORS: Int =
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }
}

/**
 * Startet den offiziellen AndroidX-[BiometricPrompt] mit Biometrie + Geräte-PIN-Fallback.
 */
object BiometricUnlockLauncher {
    fun prompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFailure: (cancelled: Boolean) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val cancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                onFailure(cancelled)
            }
        }
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(AndroidAppLockController.ALLOWED_AUTHENTICATORS)
            .build()
        runCatching {
            BiometricPrompt(activity, executor, callback).authenticate(promptInfo)
        }.onFailure {
            onFailure(false)
        }
    }
}
