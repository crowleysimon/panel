package com.crowleysimon.panel.testing.robots

import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.RowIds

/**
 * Layer-4 robot for the Setup / onboarding and key-learning screen,
 * composing [PanelActivityRobot].
 */
class SetupRobot(private val panel: PanelActivityRobot) {

    fun awaitSetupFocus() = panel.awaitListFocus("setup_row_0")

    fun leaveSetup() {
        panel.pressKey(KeyEvent.KEYCODE_BACK)
        panel.assertNotificationsTitleDisplayed()
        panel.composeRule.waitUntil(5_000) {
            panel.composeRule.onAllNodesWithTag("setup_row_0").fetchSemanticsNodes().isEmpty()
        }
    }

    /** Navigates `#` -> Settings -> row 6 (`PANEL_SETUP`) -> OK -> Setup. */
    fun openSetupFromSettings() {
        panel.pressKey(KeyEvent.KEYCODE_POUND)
        panel.awaitListFocus("row_${RowIds.THEME}")
        repeat(6) { panel.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        panel.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitSetupFocus()
    }

    /** Navigates `#` -> Settings -> digit `7` (`PANEL_SETUP`) -> Setup. */
    fun openSetupFromSettingsByShortcut() {
        panel.pressKey(KeyEvent.KEYCODE_POUND)
        panel.awaitListFocus("row_${RowIds.THEME}")
        panel.pressKey(KeyEvent.KEYCODE_7)
        awaitSetupFocus()
    }

    fun focusRow(index: Int) {
        awaitSetupFocus()
        repeat(index) { panel.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        assertRowSelected(index)
    }

    /** Recreates so the current accessibility grant is visible, then selects row 4 (panel button). */
    fun focusPanelButtonRow() {
        panel.onActivity { it.recreate() }
        panel.waitForIdle()
        awaitSetupFocus()
        repeat(4) { panel.pressKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        assertRowSelected(4)
    }

    fun activateFocusedRow() = panel.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)

    fun activateRowByDigit(digit: Int) {
        require(digit in 0..9) { "Setup shortcuts are decimal digits" }
        panel.pressKey(KeyEvent.KEYCODE_0 + digit)
    }

    fun holdOk(repeats: Int) = panel.holdKey(KeyEvent.KEYCODE_DPAD_CENTER, repeats)

    fun pressLearnedEnter() = panel.pressKey(KeyEvent.KEYCODE_ENTER)

    fun pressBack() = panel.pressKey(KeyEvent.KEYCODE_BACK)

    fun clickOkHint() {
        panel.composeRule.onNodeWithText(panel.string(R.string.key_ok)).performClick()
    }

    fun clickCallHint() {
        panel.composeRule.onNodeWithText(panel.string(R.string.key_call)).performClick()
    }

    fun clickHashHint() {
        panel.composeRule.onNodeWithText("#").performClick()
    }

    /** Grants notification listener access via Settings.Secure and resumes the panel. */
    fun grantListenerAccess() {
        val context = panel.context
        Settings.Secure.putString(
            context.contentResolver,
            ENABLED_NOTIFICATION_LISTENERS,
            "${context.packageName}/$INTERCEPTOR_CLASS",
        )
        panel.interruptAndResume()
    }

    fun assertRowSelected(index: Int) {
        panel.composeRule.onNodeWithTag("setup_row_$index").assertIsSelected()
    }

    fun assertSetupTitleDisplayed() {
        panel.composeRule.onAllNodesWithText(panel.string(R.string.title_setup))
            .onFirst()
            .assertIsDisplayed()
    }

    fun assertSetupTitleAbsent() {
        panel.composeRule.onNodeWithText(panel.string(R.string.title_setup)).assertDoesNotExist()
    }

    fun assertListenerRowStatusDisplayed(status: String) {
        panel.composeRule.onNode(hasTestTag("setup_row_0") and hasText(status)).assertIsDisplayed()
    }

    fun assertListenerRowStatusAbsent(status: String) {
        panel.composeRule.onNode(hasTestTag("setup_row_0") and hasText(status)).assertDoesNotExist()
    }

    fun assertAllGrantsHeld() {
        panel.composeRule.onAllNodesWithText(panel.string(R.string.setup_granted))
            .assertCountEquals(4)
        panel.composeRule.onAllNodesWithText(panel.string(R.string.setup_pending))
            .assertCountEquals(0)
    }

    fun assertKeyStatusDisplayed(status: String) {
        panel.composeRule.onNodeWithText(status).assertIsDisplayed()
    }

    fun assertKeyStatusAbsent(status: String) {
        panel.composeRule.onNodeWithText(status).assertDoesNotExist()
    }

    fun awaitKeyStatusDisplayed(status: String) {
        panel.composeRule.waitUntil(5_000) {
            panel.composeRule.onAllNodesWithText(status).fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun assertLearningHintsDisplayed(actionLabel: String) {
        panel.composeRule.onNodeWithText(panel.string(R.string.key_ok)).assertIsDisplayed()
        panel.composeRule.onNodeWithText(actionLabel).assertIsDisplayed()
        panel.composeRule.onNodeWithText(panel.string(R.string.key_call)).assertDoesNotExist()
        panel.composeRule.onNodeWithText("#").assertDoesNotExist()
    }

    private companion object {
        const val ENABLED_NOTIFICATION_LISTENERS = "enabled_notification_listeners"
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
    }
}
