package com.crowleysimon.panel.testing.robots.layouts

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.ScreenRobot
import org.junit.Assert.assertTrue

class TargetLayoutRobot(harness: PanelActivityRobot) : ScreenRobot<PanelActivityRobot>(harness) {
    fun leaveSetup(notificationsTitle: String) {
        driver.hardwareKey(KeyEvent.KEYCODE_BACK)
        driver.withCompose {
            onAllNodesWithText(notificationsTitle).onFirst().assertIsDisplayed()
        }
    }

    fun openQuickSettings() {
        driver.hardwareKey(KeyEvent.KEYCODE_CALL)
        driver.awaitListFocus("row_${RowIds.BRIGHTNESS}")
    }

    fun walkQuickSettings(order: List<String>, labels: List<String>) {
        // Walking all nine: the selected row is scrolled into view and its label
        // renders without being clipped away.
        order.forEachIndexed { index, rowId ->
            assertTagSelected("row_$rowId")
            assertTextDisplayed(labels[index])
            if (index < order.lastIndex) {
                driver.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
            }
        }
    }

    fun assertContextualHintBarPinned(otherPageText: String, changeHintText: String, settingsText: String) {
        assertTextDisplayed(otherPageText)
        assertTextDisplayed(changeHintText)
        driver.withCompose {
            // The contextual change hint wraps the bar onto two rows at this
            // width, so measure the bottom row's global hint rather than Call.
            val rootBottom = onRoot().fetchSemanticsNode().boundsInRoot.bottom
            val hintBottom = onNodeWithText(settingsText).fetchSemanticsNode().boundsInRoot.bottom
            val gap = rootBottom - hintBottom
            assertTrue("the hint bar must stay pinned (gap was $gap)", gap in 0f..MAX_HINT_GAP_PX)
        }
    }

    fun selectBrightnessWithNumberKey() {
        driver.hardwareKey(KeyEvent.KEYCODE_1)
    }

    fun assertBrightnessValueDisplayed() = assertTextDisplayed("50%")

    private companion object {
        const val MAX_HINT_GAP_PX = 32f
    }
}
