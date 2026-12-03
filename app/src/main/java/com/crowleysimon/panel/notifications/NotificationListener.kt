package com.crowleysimon.panel.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class NotificationListener : NotificationListenerService() {

    @Inject
    lateinit var repository: NotificationRepository

    override fun onListenerConnected() {
        instance = this
        publish()
        super.onListenerConnected()
    }

    override fun onListenerDisconnected() {
        instance = null
        // The rows are this service's reading of the system; with the service
        // gone they can no longer be verified, so they must not keep claiming
        // the shade is readable. The next connect republishes from reality.
        repository.replaceAll(emptyList())
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = publish()

    override fun onNotificationRemoved(sbn: StatusBarNotification) = publish()

    /** Re-publishes the system's current notification list (post-dismiss truth check). */
    fun refreshNow() = publish()

    private fun publish() {
        try {
            val raw = activeNotifications.orEmpty().map { it.toItem() }
            repository.replaceAll(raw)
        } catch (e: Exception) {
            // Not connected yet or racing a disconnect; the next callback republishes.
        }
    }

    private fun StatusBarNotification.toItem(): NotificationItem {
        val appLabel = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        } catch (e: Exception) {
            packageName
        }
        // The small icon's resource id belongs to the notification's package, so
        // resolve it in that package's context instead of the service's own.
        val icon = notification.smallIcon?.let { smallIcon ->
            val appContext = try {
                createPackageContext(packageName, 0)
            } catch (e: Exception) {
                this@NotificationListener
            }
            smallIcon.loadDrawable(appContext)
        }
        return NotificationItem(
            key = key,
            appName = appLabel,
            icon = icon,
            title = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: appLabel,
            body = notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "",
            postTime = postTime,
            flags = notification.flags,
            contentIntent = notification.contentIntent,
        )
    }

    companion object {
        @Volatile
        var instance: NotificationListener? = null
            private set
    }
}
