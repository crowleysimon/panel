package com.crowleysimon.panel.testing.robots.notifications

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.crowleysimon.panel.R
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.testing.nextAppStartedIntent
import java.time.Clock

/** Notification repository fixtures and real input against the production panel. */
class NotificationInteractionRobot : NotificationPanelRobot() {
    private lateinit var repository: NotificationRepository
    private lateinit var clock: Clock

    fun attach(repository: NotificationRepository, clock: Clock) {
        this.repository = repository
        this.clock = clock
    }

    fun item(
        key: String,
        title: String,
        contentIntent: PendingIntent? = null,
    ) = NotificationItem(
        key = key,
        appName = APP_NAME,
        icon = null,
        title = title,
        body = "body of $title",
        postTime = clock.millis(),
        contentIntent = contentIntent,
    )

    fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        waitForIdle()
    }

    fun intentFor(title: String): PendingIntent = PendingIntent.getActivity(
        context,
        title.hashCode(),
        Intent("com.crowleysimon.panel.PROBE", uriFor(title)),
        PendingIntent.FLAG_IMMUTABLE,
    )

    fun uriFor(title: String): Uri = Uri.parse("panel-probe://$title")

    fun selectNextNotification() = driver.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)

    fun selectDigit(digit: Int) {
        require(digit in 0..9) { "Notification shortcuts are decimal digits" }
        driver.hardwareKey(KeyEvent.KEYCODE_0 + digit)
    }

    /** Preserve the original DOWN stream and one event per Compose idle. */
    fun holdDigit(digit: Int, repeats: Int) {
        require(digit in 0..9) { "Notification shortcuts are decimal digits" }
        driver.heldHardwareKey(KeyEvent.KEYCODE_0 + digit, repeats)
    }

    fun tapNotification(key: String) = driver.withCompose {
        onNodeWithTag("notif_$key").performTouchInput { click() }
    }

    fun longPressNotification(key: String) = driver.withCompose {
        onNodeWithTag("notif_$key").performTouchInput { longClick() }
    }

    fun swipeNotificationLeft(key: String) = driver.withCompose {
        onNodeWithTag("notif_$key").performTouchInput { swipeLeft() }
    }

    fun assertNotificationSelected(key: String) = assertTagSelected("notif_$key")

    fun assertNotificationDisplayed(key: String) = assertTagDisplayed("notif_$key")

    fun assertEmptyState() {
        assertTextDisplayed(string(R.string.notifications_empty))
        assertTextDisplayed(string(R.string.notifications_empty_hint))
    }

    fun assertPendingRowRestored(title: String) {
        assertTextAbsent(string(R.string.notifications_undo_hint))
        assertTextDisplayed("1 $title")
    }

    fun nextActivityIntent(): Intent? {
        var started: Intent? = null
        runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    private companion object {
        const val APP_NAME = "ProbeApp"
    }
}
