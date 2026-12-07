package app.kiumu.accura.revolut

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.kiumu.accura.AccuraApplication
import app.kiumu.accura.StevenZone
import app.kiumu.accura.data.kern.RevolutNotificationParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Streng freiwilliger Listener für eingehende Benachrichtigungen von Revolut (`com.revolut.revolut`).
 * Legt erkannte Buchungen ausschließlich lokal als Entwurf (`DRAFT`) in Room ab und protokolliert
 * niemals Beträge, Händler oder Benachrichtigungstexte.
 */
class RevolutNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != REVOLUT_PACKAGE) return
        val app = applicationContext as? AccuraApplication ?: return
        val optInEnabled = app.graph.revolutReader?.readerEnabled?.value
            ?: AndroidRevolutReaderController.isEnabled(applicationContext)
        if (!optInEnabled) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()

        val parsed = RevolutNotificationParser.parse(
            title = title,
            text = text,
            bigText = bigText,
            subText = subText,
            postTimeMillis = sbn.postTime,
            zoneId = StevenZone,
        ) ?: return

        serviceScope.launch {
            app.graph.finance.ingestRevolutDraft(parsed)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val REVOLUT_PACKAGE = "com.revolut.revolut"
    }
}
