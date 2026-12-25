package com.crowleysimon.panel.testing.robots

import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.crowleysimon.panel.settings.RowIds
import org.junit.Assert.assertTrue

/** Hardware navigation, hint actions and focus assertions on the real panel activity. */
class FocusAndHintsRobot(driver: PanelActivityRobot) : ScreenRobot<PanelActivityRobot>(driver) {

    fun awaitSetup() {
        driver.awaitListFocus("setup_row_0")
    }

    fun awaitSettings() {
        driver.awaitListFocus("row_${RowIds.THEME}")
    }

    fun awaitNotificationFocus(key: String) {
        driver.awaitListFocus("notif_$key")
    }

    fun openSettings() {
        pressPound()
        awaitSettings()
    }

    fun closeSettingsToRoot(notificationsTitle: String) {
        pressPound()
        assertFirstTextDisplayed(notificationsTitle)
        awaitGone(THEME_ROW)
    }

    fun closeSettings() {
        pressPound()
        awaitGone(THEME_ROW)
    }

    fun leaveSetup(notificationsTitle: String) {
        driver.hardwareKey(KeyEvent.KEYCODE_BACK)
        assertFirstTextDisplayed(notificationsTitle)
        awaitGone("5 Panel button")
    }

    fun moveDown(times: Int = 1) {
        repeat(times) { driver.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
    }

    fun pressOk() {
        driver.hardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
    }

    fun dismissFocusedNotification() {
        driver.hardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
    }

    fun undoFocusedNotification() {
        driver.hardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    }

    /** Waits for a screen that is leaving an AnimatedContent transition to finish leaving. */
    fun awaitGone(text: String) {
        driver.withCompose {
            waitUntil(5_000) {
                onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
            }
        }
    }

    /** Waits until [text] is actually displayed, across an AnimatedContent transition. */
    fun awaitDisplayed(text: String) {
        driver.withCompose {
            // Advance the animation clock so the AnimatedContent slide/size transform reaches
            // its end; `waitForIdle` alone does not run the transition under Robolectric.
            mainClock.advanceTimeBy(2_000)
            waitForIdle()
            onAllNodesWithText(text).onFirst().assertIsDisplayed()
        }
    }

    fun assertSetupTitleDisplayed(title: String) {
        assertFirstTextDisplayed(title)
    }

    fun assertTextCount(text: String, expected: Int) {
        driver.withCompose {
            onAllNodesWithText(text).assertCountEquals(expected)
        }
    }

    /** The §1 height contract: the bar's bottom sits within a bar's padding of the root's. */
    fun assertHintBarPinned(label: String) {
        driver.withCompose {
            val rootBottom = onRoot().fetchSemanticsNode().boundsInRoot.bottom
            val hintBottom = onNodeWithText(label).fetchSemanticsNode().boundsInRoot.bottom
            val gap = rootBottom - hintBottom
            assertTrue(
                "the hint bar must be pinned to the bottom (gap was $gap, root bottom $rootBottom)",
                gap in 0f..MAX_HINT_GAP_PX,
            )
        }
    }

    private fun assertFirstTextDisplayed(text: String) {
        driver.withCompose {
            onAllNodesWithText(text).onFirst().assertIsDisplayed()
        }
    }

    private fun pressPound() {
        driver.hardwareKey(KeyEvent.KEYCODE_POUND)
    }

    private companion object {
        const val THEME_ROW = "1 Theme"

        /** One bar padding plus text descent, in px at the default test density. */
        const val MAX_HINT_GAP_PX = 24f
    }
}
