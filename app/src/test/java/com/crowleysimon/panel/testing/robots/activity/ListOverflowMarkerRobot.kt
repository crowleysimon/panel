package com.crowleysimon.panel.testing.robots.activity

import android.view.KeyEvent
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.ScreenRobot

class ListOverflowMarkerRobot(harness: PanelActivityRobot) : ScreenRobot<PanelActivityRobot>(harness) {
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

    fun assertOverflowMarkerIsInformational() {
        driver.withCompose {
            onNodeWithTag("list_overflow")
                .assertIsDisplayed()
                .assertTextContains("more", substring = true)
                .assertHasNoClickAction()
        }
    }

    fun walkToLastQuickSettingsRow() {
        repeat(8) { driver.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        assertTagSelected("row_${RowIds.VOLUME_ALARM}")
        assertTagAbsent("list_overflow")
    }

    fun assertFiveRowSetupFitsWithoutMarker(setupTitle: String) {
        driver.withCompose {
            onAllNodesWithText(setupTitle).onFirst().assertIsDisplayed()
            // The last of the five Setup rows is on screen, so this list really fits.
            onNodeWithTag("setup_row_4").assertIsDisplayed()
            onNodeWithTag("list_overflow").assertDoesNotExist()
        }
    }
}
