package com.crowleysimon.panel.testing.robots.panelkeys

import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.lifecycle.Lifecycle
import com.crowleysimon.panel.panel.OPEN_CHECK_DELAY_MS
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.dispatchKey
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.ScreenRobot
import java.time.Duration
import org.robolectric.Shadows.shadowOf

/** Hardware delivery remains distinct from raw dispatch so consumption stays observable. */
class HardwareKeyRobot(private val panel: PanelActivityRobot) {
    /** A normal press, delegated to the original PanelFlowSupport helper. */
    fun press(keyCode: Int) = panel.hardwareKey(keyCode)

    /** Initial down, repeats 1..N, then up, with the original event timestamps. */
    fun hold(keyCode: Int, repeats: Int) = panel.heldHardwareKey(keyCode, repeats)

    /** Raw dispatch returns ACTION_DOWN consumption instead of discarding it like [press]. */
    fun dispatch(keyCode: Int, repeatCount: Int = 0): Boolean {
        var consumed = false
        panel.runOnUiThread {
            consumed = panel.activity.dispatchKey(keyCode, repeatCount)
        }
        panel.waitForIdle()
        return consumed
    }

    /** Reaches the real controller gate without replacing its navigator or key handling. */
    fun setHardwareShortcutsEnabled(enabled: Boolean) {
        val controller = PanelActivity::class.java.getDeclaredField("controller")
            .apply { isAccessible = true }
            .get(panel.activity)
        controller.javaClass.getDeclaredField("hardwareShortcutsEnabled")
            .apply { isAccessible = true }
            .setBoolean(controller, enabled)
    }
}

/** Exact Compose observations shared by the panel-key domain robots. */
abstract class PanelKeyScreenRobot(
    driver: PanelActivityRobot,
) : ScreenRobot<PanelActivityRobot>(driver) {
    fun assertFirstTextDisplayed(text: String, substring: Boolean = false) = driver.withCompose {
        onAllNodesWithText(text, substring = substring).onFirst().assertIsDisplayed()
    }

    fun assertFirstTextAbsent(text: String) = driver.withCompose {
        onAllNodesWithText(text).onFirst().assertDoesNotExist()
    }

    fun assertTextCount(text: String, count: Int) = driver.withCompose {
        onAllNodesWithText(text).assertCountEquals(count)
    }

    fun assertTextDisplayedAt(text: String, index: Int) = driver.withCompose {
        onAllNodesWithText(text)[index].assertIsDisplayed()
    }

    fun awaitTextCount(text: String, count: Int, timeoutMillis: Long) {
        waitUntil(timeoutMillis) { textCount(text) == count }
    }
}

class NotificationPanelRobot(driver: PanelActivityRobot) : PanelKeyScreenRobot(driver) {
    fun assertUndoHintOnRow(rowTag: String, undoHint: String) = driver.withCompose {
        onNode(hasTestTag(rowTag) and hasAnyDescendant(hasText(undoHint)))
            .assertIsDisplayed()
    }
}

class QuickSettingsPanelRobot(driver: PanelActivityRobot) : PanelKeyScreenRobot(driver)

class SettingsPanelRobot(driver: PanelActivityRobot) : PanelKeyScreenRobot(driver)

/** Push/pop, focus, and Activity lifecycle mechanics for the real panel host. */
class PanelKeyNavigationRobot(
    private val panel: PanelActivityRobot,
    private val keys: HardwareKeyRobot,
) : PanelKeyScreenRobot(panel) {
    val lifecycleState: Lifecycle.State
        get() = panel.activity.lifecycle.currentState

    val isFinishing: Boolean
        get() = panel.activity.isFinishing

    fun awaitListFocus(rowTag: String) = panel.awaitListFocus(rowTag)

    fun leaveSetup(notificationsTitle: String) {
        keys.press(KeyEvent.KEYCODE_BACK)
        assertFirstTextDisplayed(notificationsTitle)
    }

    fun openQuickSettings() {
        keys.press(KeyEvent.KEYCODE_CALL)
        awaitListFocus("row_${RowIds.BRIGHTNESS}")
    }

    fun openSettings() {
        keys.press(KeyEvent.KEYCODE_POUND)
        awaitListFocus("row_${RowIds.THEME}")
    }

    fun moveTo(state: Lifecycle.State) = panel.moveActivityTo(state)

    /** A pause/resume, the real onResume trigger for re-reading platform grants. */
    fun pauseAndResume() {
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        waitForIdle()
    }

    fun elapseOpenCheck() {
        runOnUiThread {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(OPEN_CHECK_DELAY_MS + 100))
        }
    }

    fun peekNextStartedActivityForResult() = shadowOf(panel.activity).peekNextStartedActivityForResult()
}
