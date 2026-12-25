package com.crowleysimon.panel.testing.robots.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Looper
import android.service.notification.StatusBarNotification
import androidx.test.core.content.pm.ApplicationInfoBuilder
import androidx.test.core.content.pm.PackageInfoBuilder
import com.crowleysimon.panel.R
import com.crowleysimon.panel.notifications.NotificationListener
import com.crowleysimon.panel.notifications.NotificationRepository
import java.time.Duration
import org.junit.Assert.assertTrue
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController

/** The real bound listener, system notifications, and looper-driven undo timing. */
class NotificationServiceRobot : NotificationPanelRobot() {
    private lateinit var repository: NotificationRepository
    private var controller: ServiceController<*>? = null

    fun attach(repository: NotificationRepository) {
        this.repository = repository
    }

    fun listener(): NotificationListener =
        controller?.get() as? NotificationListener
            ?: Robolectric.buildService(NotificationListener::class.java)
                .create()
                .also { controller = it }
                .get() as NotificationListener

    fun connectListener() {
        listener().onListenerConnected()
    }

    fun disconnectListener() {
        listener().onListenerDisconnected()
    }

    fun systemCancelAndRemove(notification: StatusBarNotification) {
        listener().cancelNotification(notification.key)
        listener().onNotificationRemoved(notification)
    }

    fun isActive(key: String): Boolean = listener().activeNotifications.any { it.key == key }

    fun closeListener() {
        (controller?.get() as? NotificationListener)?.onListenerDisconnected()
        controller?.destroy()
        controller = null
    }

    /** Resource preparation is intentionally off callback; pump the Robolectric looper too. */
    fun awaitPublication(predicate: () -> Boolean) {
        val deadline = System.nanoTime() + PUBLICATION_TIMEOUT_NANOS
        do {
            runOnUiThread {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10))
            }
            waitForIdle()
            if (predicate()) return
            Thread.sleep(5)
        } while (System.nanoTime() < deadline)
        assertTrue(
            "snapshot must match active notifications; " +
                "active=${listener().activeNotifications.map { it.key }} " +
                "published=${repository.items.value.map { it.key }}",
            predicate(),
        )
    }

    /**
     * Register an installed app and label so the production row resolves the
     * package manager entry rather than falling back to its package id.
     */
    fun installApp(pkg: String, label: String) {
        val app = ApplicationInfoBuilder.newBuilder().setPackageName(pkg).build()
        app.nonLocalizedLabel = label
        val info = PackageInfoBuilder.newBuilder()
            .setPackageName(pkg)
            .setApplicationInfo(app)
            .build()
        shadowOf(context.packageManager).installPackage(info)
    }

    fun createSmallIcon(): Icon = Icon.createWithResource(context, android.R.drawable.ic_dialog_info)

    /** A real notification on the system, without telling the listener yet. */
    fun addActive(
        title: String,
        body: String = "body of $title",
        flags: Int = 0,
        pkg: String = CHAT,
        smallIcon: Icon? = null,
    ): StatusBarNotification {
        val notification = if (smallIcon == null) {
            Notification()
        } else {
            Notification.Builder(context, "notification-service-flow-test")
                .setSmallIcon(smallIcon)
                .build()
        }.apply {
            extras.putCharSequence(Notification.EXTRA_TITLE, title)
            extras.putCharSequence(Notification.EXTRA_TEXT, body)
            this.flags = flags
            contentIntent = PendingIntent.getActivity(
                context,
                title.hashCode(),
                Intent("com.crowleysimon.panel.PROBE"),
                PendingIntent.FLAG_IMMUTABLE,
            )
        }
        shadowOf(listener()).addActiveNotification(pkg, notification.hashCode(), notification)
        return listener().activeNotifications.last()
    }

    /** The real system callback: a notification is now on screen. */
    fun post(
        title: String,
        body: String = "body of $title",
        flags: Int = 0,
        pkg: String = CHAT,
        smallIcon: Icon? = null,
    ): StatusBarNotification = addActive(title, body, flags, pkg, smallIcon)
        .also {
            listener().onNotificationPosted(it)
            awaitPublication {
                val visible = listener().activeNotifications.count { notification ->
                    notification.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
                }
                repository.items.value.size == visible
            }
        }

    /** Wait out the undo window on the real main looper. */
    fun expireUndoWindow() {
        runOnUiThread {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(UNDO_WINDOW_PLUS))
        }
        waitForIdle()
    }

    fun assertUnavailableWithout(vararg titles: String) {
        titles.forEach { assertTextCount(it, 0, substring = true) }
        assertTextCount(string(R.string.notifications_unavailable), 1)
    }

    private companion object {
        const val PUBLICATION_TIMEOUT_NANOS = 30_000_000_000L
        const val CHAT = "com.example.chat"

        /** MAX_PENDING_DISMISS_MS plus a margin, in ms. */
        const val UNDO_WINDOW_PLUS = 5_500L
    }
}
