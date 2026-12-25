package com.crowleysimon.panel.testing.robots

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import com.crowleysimon.panel.settings.RowIds

/** Screen interactions for learning, showing and leaving the panel-button capture flow. */
class KeyLearningRobot(driver: PanelActivityRobot) : ScreenRobot<PanelActivityRobot>(driver) {

    fun awaitSetup() {
        driver.awaitListFocus("setup_row_0")
    }

    fun awaitSettings() {
        driver.awaitListFocus("row_${RowIds.THEME}")
    }

    /** Four downs from the grant rows: row 4 is the panel button. */
    fun focusButtonRow() {
        driver.onActivity { it.recreate() }
        waitForIdle()
        awaitSetup()
        moveDown(4)
    }

    /**
     * Six downs and OK, rather than the "7" number shortcut: the shortcut selects
     * the row and then confirms using the selection as it was *before* the press,
     * so on the Settings screen it moves without activating.
     */
    fun openSetup() {
        pressPound()
        awaitSettings()
        moveDown(6)
        pressOk()
        awaitSetup()
    }

    fun pressOk() {
        driver.hardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
    }

    fun holdOk(repeats: Int) {
        driver.heldHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER, repeats)
    }

    fun pressLearnedEnter() {
        driver.hardwareKey(KeyEvent.KEYCODE_ENTER)
    }

    fun pressPound() {
        driver.hardwareKey(KeyEvent.KEYCODE_POUND)
    }

    fun holdPound(repeats: Int) {
        driver.heldHardwareKey(KeyEvent.KEYCODE_POUND, repeats)
    }

    fun pressBack() {
        driver.hardwareKey(KeyEvent.KEYCODE_BACK)
    }

    fun recreateLearningActivity() {
        driver.onActivity { it.recreate() }
        waitForIdle()
    }

    fun assertListenerRowDisplayed(status: String) {
        driver.withCompose {
            onNode(rowWithStatus(status)).assertIsDisplayed()
        }
    }

    fun assertListenerRowAbsent(status: String) {
        driver.withCompose {
            onNode(rowWithStatus(status)).assertDoesNotExist()
        }
    }

    fun assertSetupTitleDisplayed(title: String) {
        assertFirstTextDisplayed(title)
    }

    fun assertNotificationsTitleDisplayed(title: String) {
        assertFirstTextDisplayed(title)
    }

    fun assertThemeRowDisplayed(title: String) {
        assertFirstTextDisplayed(title)
    }

    /** Preserve the original node-presence wait outside any store polling loop. */
    fun awaitTextPresent(text: String) {
        driver.withCompose {
            waitUntil(5_000) {
                onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    private fun assertFirstTextDisplayed(text: String) {
        driver.withCompose {
            onAllNodesWithText(text).onFirst().assertIsDisplayed()
        }
    }

    private fun moveDown(times: Int) {
        repeat(times) { driver.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
    }

    private fun rowWithStatus(label: String) =
        hasTestTag("setup_row_0") and hasText(label)
}
