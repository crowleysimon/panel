package com.crowleysimon.panel.testing.robots.settings

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.lifecycle.Lifecycle
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.ScreenRobot

/** Settings navigation and rendering over the real [com.crowleysimon.panel.panel.PanelActivity]. */
open class SettingsActivityRobot(
    activityDriver: PanelActivityRobot,
) : ScreenRobot<PanelActivityRobot>(activityDriver) {

    /** Leaves Setup with the original hardware-key path and opens the seven Settings rows. */
    fun openSettingsFromSetup() {
        driver.hardwareKey(KeyEvent.KEYCODE_BACK)
        driver.hardwareKey(KeyEvent.KEYCODE_POUND)
        awaitSettingsFocus()
    }

    fun openSettingsAt(index: Int, settingsOrder: List<String>) {
        openSettingsFromSetup()
        repeat(index) { selectNextRow() }
        assertRowSelected(settingsOrder[index])
    }

    fun awaitSettingsFocus() = driver.awaitListFocus("row_${RowIds.THEME}")

    fun awaitSetupFocus() = driver.awaitListFocus("setup_row_0")

    fun selectNextRow() = driver.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)

    fun cycleChoiceForward() = driver.hardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun cycleChoiceBackward() = driver.hardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)

    fun activateRow() = driver.hardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

    fun tapRow(rowId: String) = clickTag("row_$rowId")

    fun assertRowSelected(rowId: String) = assertTagSelected("row_$rowId")

    fun assertRowExists(rowId: String) = assertTagExists("row_$rowId")

    fun assertRowDisplayed(rowId: String) = assertTagDisplayed("row_$rowId")

    fun assertFirstTextDisplayed(text: String) {
        driver.withCompose {
            onAllNodesWithText(text).onFirst().assertIsDisplayed()
        }
    }

    fun awaitTextPresent(text: String) {
        waitUntil(5_000) { textCount(text) > 0 }
    }

    fun awaitTextAbsent(text: String) {
        waitUntil(5_000) { textCount(text) == 0 }
    }

    fun interruptAndResume() {
        driver.moveActivityTo(Lifecycle.State.CREATED)
        driver.moveActivityTo(Lifecycle.State.RESUMED)
        waitForIdle()
    }

    /** Runs the original guarded activity recreation; the test still owns its counter. */
    fun recreateActiveActivity(beforeRecreate: () -> Unit) {
        driver.onActivity { activity ->
            if (!activity.isDestroyed) {
                beforeRecreate()
                activity.recreate()
            }
        }
    }

    /** Scenario recreation deliberately has no implicit idle wait, matching the original hosts. */
    fun recreateActivity() = driver.recreateActivity()

    fun nextAppIntent(): Intent? = runOnUiThread { nextAppStartedIntent() }
}
