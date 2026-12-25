package com.crowleysimon.panel.testing.robots

import android.view.KeyEvent
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import com.crowleysimon.panel.settings.RowIds

/** Real-activity interactions for Settings' focused-row number shortcuts. */
class SettingsNumberShortcutRobot(driver: PanelActivityRobot) : ScreenRobot<PanelActivityRobot>(driver) {

    fun openSettings() {
        driver.hardwareKey(KeyEvent.KEYCODE_BACK)      // leave Setup
        driver.hardwareKey(KeyEvent.KEYCODE_POUND)
        awaitSettingsTheme()
    }

    fun awaitSettingsTheme() {
        driver.awaitListFocus("row_${RowIds.THEME}")
    }

    fun moveDown(times: Int = 1) {
        repeat(times) { driver.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
    }

    fun pressDigitOne() {
        driver.hardwareKey(KEYCODE_1)
    }

    fun pressDigitThree() {
        driver.hardwareKey(KEYCODE_3)
    }

    fun holdDigitThree(repeats: Int) {
        driver.heldHardwareKey(KEYCODE_3, repeats)
    }

    fun cycleSelectedRowRight() {
        driver.hardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    }

    /** Keep the original first-node selector even for this absence assertion. */
    fun assertFirstTextAbsent(text: String) {
        driver.withCompose {
            onAllNodesWithText(text).onFirst().assertDoesNotExist()
        }
    }

    private companion object {
        const val KEYCODE_1 = KeyEvent.KEYCODE_1
        const val KEYCODE_3 = KeyEvent.KEYCODE_3
    }
}
