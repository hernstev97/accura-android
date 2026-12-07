package app.kiumu.accura.security

import app.kiumu.accura.reminder.DataAgeReminderEvaluator
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockControllerTest {

    @Test
    fun `Deaktivierte Sperre startet entsperrt und bleibt nach Hintergrund entsperrt`() {
        var now = 1_000L
        val controller = DefaultAppLockController(
            storage = InMemoryAppLockStorage(enabled = false, timeout = AppLockTimeout.IMMEDIATE),
            nowElapsedMs = { now },
            checkDeviceAuthAvailable = { true },
        )

        assertFalse(controller.state.value.enabled)
        assertFalse(controller.state.value.locked)

        controller.onAppBackgrounded()
        now += 600_000L
        controller.onAppForegrounded()
        assertFalse(controller.state.value.locked)
    }

    @Test
    fun `Aktivierte Sperre startet beim Kaltstart sofort gesperrt und entsperrt nach Biometrie`() {
        var now = 1_000L
        val controller = DefaultAppLockController(
            storage = InMemoryAppLockStorage(enabled = true, timeout = AppLockTimeout.ONE_MINUTE),
            nowElapsedMs = { now },
            checkDeviceAuthAvailable = { true },
        )

        assertTrue(controller.state.value.enabled)
        assertTrue(controller.state.value.locked)

        controller.onUnlockSucceeded()
        assertFalse(controller.state.value.locked)
    }

    @Test
    fun `Timeout Sofort sperrt direkt beim Wechsel in den Hintergrund`() {
        var now = 10_000L
        val controller = DefaultAppLockController(
            storage = InMemoryAppLockStorage(enabled = true, timeout = AppLockTimeout.IMMEDIATE),
            nowElapsedMs = { now },
            checkDeviceAuthAvailable = { true },
        )
        controller.onUnlockSucceeded()
        assertFalse(controller.state.value.locked)

        controller.onAppBackgrounded()
        assertTrue(controller.state.value.locked)

        now += 100L
        controller.onAppForegrounded()
        assertTrue(controller.state.value.locked)
    }

    @Test
    fun `Timeout 1 Minute und 5 Minuten respektieren genaue Zeitgrenzen`() {
        var now = 10_000L
        val controller = DefaultAppLockController(
            storage = InMemoryAppLockStorage(enabled = true, timeout = AppLockTimeout.ONE_MINUTE),
            nowElapsedMs = { now },
            checkDeviceAuthAvailable = { true },
        )
        controller.onUnlockSucceeded()

        // 59 Sekunden im Hintergrund -> bleibt entsperrt
        controller.onAppBackgrounded()
        assertFalse(controller.state.value.locked)
        now += 59_999L
        controller.onAppForegrounded()
        assertFalse(controller.state.value.locked)

        // Genau 60 Sekunden im Hintergrund -> sperrt
        controller.onAppBackgrounded()
        now += 60_000L
        controller.onAppForegrounded()
        assertTrue(controller.state.value.locked)

        controller.onUnlockSucceeded()
        controller.setTimeout(AppLockTimeout.FIVE_MINUTES)
        assertEquals(AppLockTimeout.FIVE_MINUTES, controller.state.value.timeout)

        // 4 Minuten 59 Sekunden -> bleibt entsperrt
        controller.onAppBackgrounded()
        now += 299_999L
        controller.onAppForegrounded()
        assertFalse(controller.state.value.locked)

        // 5 Minuten -> sperrt
        controller.onAppBackgrounded()
        now += 300_000L
        controller.onAppForegrounded()
        assertTrue(controller.state.value.locked)
    }

    @Test
    fun `Ohne Geraete-Bildschirmsperre laesst sich die Sperre nicht aktivieren und Ausschalten entsperrt`() {
        var authAvailable = false
        val controller = DefaultAppLockController(
            storage = InMemoryAppLockStorage(enabled = false),
            nowElapsedMs = { 0L },
            checkDeviceAuthAvailable = { authAvailable },
        )

        controller.setEnabled(true)
        assertFalse(controller.state.value.enabled)
        assertFalse(controller.state.value.deviceAuthAvailable)

        authAvailable = true
        controller.setEnabled(true)
        assertTrue(controller.state.value.enabled)
        assertTrue(controller.state.value.deviceAuthAvailable)
        assertFalse(controller.state.value.locked)

        controller.lockNow()
        assertTrue(controller.state.value.locked)

        controller.setEnabled(false)
        assertFalse(controller.state.value.enabled)
        assertFalse(controller.state.value.locked)
    }

    @Test
    fun `Rueckwaerts laufende Uhr sperrt sicherheitsorientiert`() {
        var now = 100_000L
        val controller = DefaultAppLockController(
            storage = InMemoryAppLockStorage(enabled = true, timeout = AppLockTimeout.FIVE_MINUTES),
            nowElapsedMs = { now },
            checkDeviceAuthAvailable = { true },
        )
        controller.onUnlockSucceeded()
        controller.onAppBackgrounded()
        now = 50_000L // Uhr sprungartig rueckwaerts
        controller.onAppForegrounded()
        assertTrue(controller.state.value.locked)
    }

    @Test
    fun `Datenalter-Erinnerung feuert ab Schwellwert und hoechstens einmal pro Tag`() {
        val today = LocalDate.of(2026, 8, 15)
        // Keine Staende -> keine Erinnerung
        assertFalse(DataAgeReminderEvaluator.shouldNotify(null, today, 7, null))
        // 6 Tage alt bei Schwelle 7 -> keine Erinnerung
        assertFalse(DataAgeReminderEvaluator.shouldNotify(today.minusDays(6), today, 7, null))
        // Genau 7 Tage alt -> Erinnerung
        assertTrue(DataAgeReminderEvaluator.shouldNotify(today.minusDays(7), today, 7, null))
        // Heute bereits erinnert -> keine doppelte Benachrichtigung
        assertFalse(DataAgeReminderEvaluator.shouldNotify(today.minusDays(10), today, 7, today))
        // Gestern erinnert, heute wieder faellig -> erlaubt
        assertTrue(DataAgeReminderEvaluator.shouldNotify(today.minusDays(10), today, 7, today.minusDays(1)))
        // 14-Tage-Schwelle
        assertFalse(DataAgeReminderEvaluator.shouldNotify(today.minusDays(13), today, 14, null))
        assertTrue(DataAgeReminderEvaluator.shouldNotify(today.minusDays(14), today, 14, null))
    }
}
