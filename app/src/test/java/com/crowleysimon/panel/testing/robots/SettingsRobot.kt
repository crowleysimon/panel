package com.crowleysimon.panel.testing.robots

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.ui.screens.settings.SettingsViewModel

/**
 * Layer-4 robot for the pushed Settings screen (theme, hint bar style, jump rows,
 * number shortcuts, and family preferences), composing [PanelActivityRobot].
 */
class SettingsRobot(private val panel: PanelActivityRobot) {

    fun openSettings() = panel.openSettings()

    /** Leaves Setup with Back, opens Settings with `#`, and awaits focus on Theme. */
    fun openSettingsFromSetup() {
        panel.pressKey(KeyEvent.KEYCODE_BACK)
        panel.openSettings()
    }

    /** Leaves Setup via the back dispatcher, yields, then opens Settings with `#`. */
    fun openSettingsViaBackDispatcher() {
        panel.pressBackDispatcher()
        panel.openSettings()
    }

    fun openSettingsAt(index: Int, settingsOrder: List<String>) {
        openSettingsFromSetup()
        repeat(index) { selectNextRow() }
        assertRowSelected(settingsOrder[index])
    }

    fun closeSettings() {
        panel.pressKey(KeyEvent.KEYCODE_POUND)
        awaitSettingsGone()
    }

    fun awaitSettingsFocus() = panel.awaitListFocus("row_${RowIds.THEME}")

    fun awaitSettingsGone() {
        panel.composeRule.waitUntil(5_000) {
            panel.composeRule.onAllNodesWithTag("row_${RowIds.THEME}")
                .fetchSemanticsNodes()
                .isEmpty()
        }
    }

    fun selectNextRow() = panel.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)

    fun moveDown(times: Int = 1) {
        repeat(times) { selectNextRow() }
    }

    fun cycleChoiceForward() = panel.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun cycleChoiceBackward() = panel.pressKey(KeyEvent.KEYCODE_DPAD_LEFT)

    fun activateRow() = panel.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)

    fun pressDigit(digit: Int) {
        require(digit in 0..9) { "Settings shortcuts are decimal digits" }
        panel.pressKey(KeyEvent.KEYCODE_0 + digit)
    }

    fun holdDigit(digit: Int, repeats: Int) {
        require(digit in 0..9) { "Settings shortcuts are decimal digits" }
        panel.holdKey(KeyEvent.KEYCODE_0 + digit, repeats)
    }

    fun tapRow(rowId: String) {
        panel.composeRule.onNodeWithTag("row_$rowId").performClick()
    }

    fun clickChangeHint() {
        panel.composeRule.onNodeWithText("←→").performClick()
    }

    fun clickHashHint() {
        panel.composeRule.onNodeWithText("#").performClick()
    }

    fun clickCallHint() {
        panel.composeRule.onNodeWithText(panel.string(R.string.key_call)).performClick()
    }

    fun captureSettingsViewModel(): SettingsViewModel {
        lateinit var settingsViewModel: SettingsViewModel
        panel.onActivity { settingsViewModel = ViewModelProvider(it)[SettingsViewModel::class.java] }
        return settingsViewModel
    }

    fun nextAppIntent(): Intent? = panel.nextAppIntent()

    fun assertRowSelected(rowId: String) {
        panel.composeRule.onNodeWithTag("row_$rowId").assertIsSelected()
    }

    fun assertRowExists(rowId: String) {
        panel.composeRule.onNodeWithTag("row_$rowId").assertExists()
    }

    fun assertRowDisplayed(rowId: String) {
        panel.composeRule.onNodeWithTag("row_$rowId").assertIsDisplayed()
    }

    fun assertThemeRowDisplayed() {
        panel.composeRule.onAllNodesWithText("1 ${panel.string(R.string.row_theme)}")
            .onFirst()
            .assertIsDisplayed()
    }

    fun assertThemeRowAbsent() {
        panel.composeRule.onNodeWithText("1 ${panel.string(R.string.row_theme)}")
            .assertDoesNotExist()
    }

    fun assertChoiceHintsDisplayed() {
        panel.composeRule.onNodeWithText("←→").assertIsDisplayed()
        panel.composeRule.onNodeWithText(panel.string(R.string.hint_change)).assertIsDisplayed()
    }

    fun assertChoiceHintsAbsent() {
        panel.composeRule.onAllNodesWithText("←→").assertCountEquals(0)
    }

    fun assertThemeValueDisplayed(labelResId: Int) {
        panel.composeRule.onAllNodesWithText(panel.string(labelResId)).onFirst().assertIsDisplayed()
    }

    fun assertHintBarStyleValueDisplayed(labelResId: Int) {
        panel.composeRule.onNodeWithText(panel.string(labelResId)).assertIsDisplayed()
    }

    fun assertHintLabelDisplayed(labelResId: Int) {
        panel.composeRule.onNodeWithText(panel.string(labelResId)).assertIsDisplayed()
    }

    fun assertHintLabelAbsent(labelResId: Int) {
        panel.composeRule.onAllNodesWithText(panel.string(labelResId)).assertCountEquals(0)
    }

    fun awaitHintLabelDisplayed(labelResId: Int) {
        val label = panel.string(labelResId)
        panel.composeRule.waitUntil(5_000) {
            panel.composeRule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun awaitHintLabelAbsent(labelResId: Int) {
        val label = panel.string(labelResId)
        panel.composeRule.waitUntil(5_000) {
            panel.composeRule.onAllNodesWithText(label).fetchSemanticsNodes().isEmpty()
        }
    }

    fun assertMirrorFailedMessageDisplayed() {
        panel.composeRule.onAllNodesWithText(panel.string(R.string.msg_family_mirror_failed))
            .onFirst()
            .assertIsDisplayed()
    }
}
