package com.crowleysimon.panel.testing.robots.activity

import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.ScreenRobot
import java.time.Duration
import org.robolectric.Shadows.shadowOf

class PanelActivityFlowRobot(
    private val activity: PanelActivityRobot,
) : ScreenRobot<PanelActivityRobot>(activity) {
    fun dispatchCall() = activity.dispatchPanelKey(KeyEvent.KEYCODE_CALL)

    fun dispatchPound() = activity.dispatchPanelKey(KeyEvent.KEYCODE_POUND)

    fun dispatchBack() = activity.dispatchPanelKey(KeyEvent.KEYCODE_BACK)

    fun assertFirstTextDisplayed(text: String, substring: Boolean = false) = driver.withCompose {
        onAllNodesWithText(text, substring = substring).onFirst().assertIsDisplayed()
    }

    fun assertTextCount(text: String, count: Int, substring: Boolean = false) = driver.withCompose {
        onAllNodesWithText(text, substring = substring).assertCountEquals(count)
    }

    fun clickFirstWifiRow() = driver.withCompose {
        onAllNodesWithText("Wi-Fi", substring = true).onFirst().performClick()
    }

    fun readStartedAppIntent(): Intent? {
        var started: Intent? = null
        runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    fun interruptAndResume() {
        activity.moveActivityTo(Lifecycle.State.CREATED)
        activity.moveActivityTo(Lifecycle.State.RESUMED)
    }

    fun clickHashHint() = driver.withCompose { onNodeWithText("#").performClick() }

    fun advanceMainLooperThirtySecondsAndWait() {
        runOnUiThread {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30))
        }
        waitForIdle()
    }
}

class NavigatorRestoreRobot(
    private val activity: PanelActivityRobot,
) : ScreenRobot<PanelActivityRobot>(activity) {
    /** The launcher entry lands on Setup; `#` pops to the root and pushes Settings. */
    fun openSettings() {
        activity.hardwareKey(KeyEvent.KEYCODE_POUND)
        activity.awaitListFocus("row_${RowIds.THEME}")
    }

    fun flipToQuickSettings() = activity.hardwareKey(KeyEvent.KEYCODE_CALL)

    fun recreateAndWait() {
        activity.recreateActivity()
        waitForIdle()
    }

    fun assertFirstTextDisplayed(text: String) = driver.withCompose {
        onAllNodesWithText(text).onFirst().assertIsDisplayed()
    }
}
