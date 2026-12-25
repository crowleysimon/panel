package com.crowleysimon.panel.testing.robots.notifications

import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.R
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.ScreenRobot
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Real activity host, notification access gate, and shared row mechanics. */
abstract class NotificationPanelRobot : ScreenRobot<PanelActivityRobot>(PanelActivityRobot()), TestRule {
    final override fun apply(base: Statement, description: Description): Statement =
        driver.apply(base, description)

    protected val context: Context
        get() = ApplicationProvider.getApplicationContext()

    protected fun string(id: Int, vararg args: Any): String =
        if (args.isEmpty()) context.getString(id) else context.getString(id, *args)

    fun leaveSetup() {
        driver.hardwareKey(KeyEvent.KEYCODE_BACK)
        assertFirstTextDisplayed(string(R.string.title_notifications))
    }

    /**
     * Listener access is a secure setting, not a runtime permission. Recreate the
     * original pause/resume so PanelActivity observes the grant and refreshes.
     */
    fun grantListenerAccess() {
        setListenerAccess(INTERCEPTOR_CLASS)
        resumePanel()
    }

    fun revokeListenerAccessAndResume() {
        Settings.Secure.putString(
            context.contentResolver,
            ENABLED_NOTIFICATION_LISTENERS,
            null,
        )
        resumePanel()
    }

    private fun setListenerAccess(interceptorClass: String) {
        Settings.Secure.putString(
            context.contentResolver,
            ENABLED_NOTIFICATION_LISTENERS,
            "${context.packageName}/$interceptorClass",
        )
    }

    private fun resumePanel() {
        driver.moveActivityTo(Lifecycle.State.CREATED)
        driver.moveActivityTo(Lifecycle.State.RESUMED)
        waitForIdle()
    }

    fun awaitNotificationFocus(key: String) = driver.awaitListFocus("notif_$key")

    fun dismissFocusedNotification() = driver.hardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)

    fun undoFocusedNotification() = driver.hardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun confirmFocusedNotification() = driver.hardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

    fun assertFirstTextDisplayed(text: String, substring: Boolean = false) = driver.withCompose {
        onAllNodesWithText(text, substring = substring).onFirst().assertIsDisplayed()
    }

    fun assertTextCount(text: String, count: Int, substring: Boolean = false) = driver.withCompose {
        onAllNodesWithText(text, substring = substring).assertCountEquals(count)
    }

    fun assertUndoHintCount(count: Int) = assertTextCount(string(R.string.notifications_undo_hint), count)

    private companion object {
        const val ENABLED_NOTIFICATION_LISTENERS = "enabled_notification_listeners"
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
    }
}
