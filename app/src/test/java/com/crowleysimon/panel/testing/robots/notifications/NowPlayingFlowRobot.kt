package com.crowleysimon.panel.testing.robots.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.R
import com.crowleysimon.panel.media.NowPlayingState
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.testing.FakeMediaSessionSource
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.ScreenRobot
import java.time.Clock

/** Drives the real panel's notification list through its media source and hardware keys. */
class NowPlayingFlowRobot(
    panel: PanelActivityRobot,
    private val source: FakeMediaSessionSource,
    private val repository: NotificationRepository,
    private val clock: Clock,
) : ScreenRobot<PanelActivityRobot>(panel) {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context.getString(id)

    fun leaveSetupAndGrantAccess() {
        driver.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
        awaitAnyText(string(R.string.notifications_no_access), timeoutMillis = 5_000)
        Settings.Secure.putString(
            context.contentResolver,
            "enabled_notification_listeners",
            "${context.packageName}/$INTERCEPTOR_CLASS",
        )
        driver.moveActivityTo(Lifecycle.State.CREATED)
        driver.moveActivityTo(Lifecycle.State.RESUMED)
        waitForIdle()
        awaitAnyText(string(R.string.notifications_empty), timeoutMillis = 5_000)
    }

    fun moveActivityTo(state: Lifecycle.State) {
        driver.moveActivityTo(state)
        waitForIdle()
    }

    fun emitNowPlaying(state: NowPlayingState?) = source.emit(state)

    fun seed(vararg notifications: Pair<String, String>) {
        repository.replaceAll(notifications.map { (key, title) -> item(key, title) })
        waitForIdle()
    }

    fun seedWithContentIntent(key: String, title: String) {
        repository.replaceAll(listOf(item(key, title, intentFor(title))))
        waitForIdle()
    }

    private fun item(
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

    private fun intentFor(title: String): PendingIntent = PendingIntent.getActivity(
        context,
        title.hashCode(),
        Intent("com.crowleysimon.panel.PROBE", Uri.parse("panel-probe://$title")),
        PendingIntent.FLAG_IMMUTABLE,
    )

    fun nextActivityIntent(): Intent? {
        var started: Intent? = null
        runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    fun awaitNowPlayingFocus() = driver.awaitListFocus("now_playing_row")
    fun awaitNotificationFocus(key: String) = driver.awaitListFocus("notif_$key")
    fun pressHardwareKey(keyCode: Int) = driver.hardwareKey(keyCode)
    fun holdHardwareKey(keyCode: Int, repeats: Int) = driver.heldHardwareKey(keyCode, repeats)
    fun dispatchPanelKey(keyCode: Int): Boolean {
        val consumed = driver.dispatchPanelKey(keyCode)
        waitForIdle()
        return consumed
    }

    fun assertEmptyStateDisplayed() = assertTextDisplayed(string(R.string.notifications_empty))
    fun assertEmptyStateAbsent() = assertTextAbsent(string(R.string.notifications_empty))

    fun assertNowPlayingDetails(title: String, subtitle: String) {
        assertTextDisplayed(string(R.string.now_playing_label))
        assertTextDisplayed("1 $title")
        assertTextDisplayed(subtitle)
    }

    fun assertNowPlayingSelected() = assertTagSelected("now_playing_row")
    fun assertNowPlayingDisplayed() = assertTagDisplayed("now_playing_row")
    fun assertNotificationSelected(key: String) = assertTagSelected("notif_$key")

    fun assertPlayingHints() {
        assertTextDisplayed(string(R.string.now_playing_pause))
        assertTextDisplayed(string(R.string.now_playing_skip_back))
        assertTextDisplayed(string(R.string.now_playing_skip_forward))
        assertTextDisplayed(string(R.string.hint_open))
    }

    fun awaitPlayHint() = awaitAnyText(string(R.string.now_playing_play), timeoutMillis = 5_000)
    fun assertPlayHintDisplayed() = assertTextDisplayed(string(R.string.now_playing_play))
    fun assertPlayHintAbsent() = assertTextAbsent(string(R.string.now_playing_play))
    fun assertDismissHintDisplayed() = assertTextDisplayed(string(R.string.hint_dismiss))

    fun awaitNowPlayingArrival() =
        awaitAnyText(string(R.string.now_playing_label), timeoutMillis = 5_000)

    fun awaitNowPlayingRemoval() {
        waitUntil(timeoutMillis = 5_000) {
            textCount(string(R.string.now_playing_label)) == 0
        }
    }

    fun clickBack() = clickTag("now_playing_back")
    fun clickPlayPause() = clickTag("now_playing_play_pause")
    fun clickForward() = clickTag("now_playing_forward")
    fun clickOpenPlayer() = clickTag("now_playing_open")

    private companion object {
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
        const val APP_NAME = "ProbeApp"
    }
}
