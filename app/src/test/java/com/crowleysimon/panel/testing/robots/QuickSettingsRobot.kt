package com.crowleysimon.panel.testing.robots

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.RowIds

/**
 * Layer-4 domain robot for the Quick settings page, composing [PanelActivityRobot].
 */
class QuickSettingsRobot(private val panel: PanelActivityRobot) {

    fun openQuickSettings() = panel.openQuickSettings()

    /** Leaves Setup, opens Quick settings, and walks down to [rowId] with the D-pad. */
    fun openQuickSettingsAt(rowId: String) {
        SetupRobot(panel).leaveSetup()
        openQuickSettings()
        walkToRow(rowId)
    }

    /** Walks between known rows, preserving one down/up dispatch and idle per step. */
    fun walkToRow(rowId: String, fromRowId: String = RowIds.BRIGHTNESS) {
        repeat(ORDER.indexOf(rowId) - ORDER.indexOf(fromRowId)) {
            panel.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        }
        assertRowSelected(rowId)
    }

    /** A pause/resume re-reads the rows through `onStart -> SettingsController.refresh`. */
    fun resumePanel() = panel.interruptAndResume()

    /** Keeps the Compose idle after a production platform callback or broadcast. */
    fun awaitQuickSettingsRefresh() = panel.waitForIdle()

    fun increaseSelectedRow() = panel.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun decreaseSelectedRow() = panel.pressKey(KeyEvent.KEYCODE_DPAD_LEFT)

    fun activateSelectedRow() = panel.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)

    fun pressNumberShortcut(number: Int) = panel.pressKey(KeyEvent.KEYCODE_0 + number)

    fun holdIncrease(repeats: Int) = panel.holdKey(KeyEvent.KEYCODE_DPAD_RIGHT, repeats)

    fun tapRow(rowId: String) {
        panel.composeRule.onNodeWithTag("row_$rowId").performClick()
    }

    fun clickChangeHint() {
        panel.composeRule.onNodeWithText("←→").performClick()
    }

    fun dragBrightnessSliderOneStep() {
        panel.composeRule.onNodeWithTag("slider_${RowIds.BRIGHTNESS}").performTouchInput {
            down(center)
            moveTo(center + Offset(width * 0.12f, 0f))
            up()
        }
    }

    fun nextAppStartedIntent(): Intent? = panel.nextAppIntent()

    fun assertQuickSettingsTitleDisplayed() = panel.assertQuickSettingsTitleDisplayed()

    fun assertQuickSettingsTitleAbsent() = panel.assertQuickSettingsTitleAbsent()

    fun assertRowSelected(rowId: String) {
        panel.composeRule.onNodeWithTag("row_$rowId").assertIsSelected()
    }

    fun assertRowDisplayed(rowId: String) {
        panel.composeRule.onNodeWithTag("row_$rowId").assertIsDisplayed()
    }

    fun assertTorchUnavailableDisplayed() {
        panel.composeRule.onNodeWithText(panel.string(R.string.reason_torch_unavailable))
            .assertIsDisplayed()
    }

    fun assertTorchUnavailableDisplayedOnRow() {
        panel.composeRule.onNode(
            hasTestTag("row_${RowIds.FLASHLIGHT}") and
                hasText(panel.string(R.string.reason_torch_unavailable)),
        ).assertIsDisplayed()
    }

    fun assertDndAccessRequiredDisplayedOnRow() {
        panel.composeRule.onNode(
            hasTestTag("row_${RowIds.DND}") and
                hasText(panel.string(R.string.reason_needs_dnd_access)),
        ).assertIsDisplayed()
    }

    fun assertWriteSettingsReasonCount(count: Int) {
        val reason = panel.string(R.string.reason_needs_write_settings)
        val nodes = panel.composeRule.onAllNodesWithText(reason)
        nodes.assertCountEquals(count)
        repeat(count) { index -> nodes[index].assertIsDisplayed() }
    }

    fun assertFlashlightLabelDisplayed() {
        panel.composeRule.onNodeWithText("3 ${panel.string(R.string.row_flashlight)}")
            .assertIsDisplayed()
    }

    fun assertFirstFlashlightLabelDisplayed() {
        panel.composeRule.onAllNodesWithText("3 ${panel.string(R.string.row_flashlight)}")
            .onFirst()
            .assertIsDisplayed()
    }

    fun assertBrightnessPercentageDisplayed(percent: Int) {
        panel.composeRule.onNodeWithText("$percent%").assertIsDisplayed()
    }

    fun assertBrightnessPercentageAbsent(percent: Int) {
        panel.composeRule.onNodeWithText("$percent%").assertDoesNotExist()
    }

    fun assertBrightnessSliderValue(percent: Float) {
        panel.composeRule.onNodeWithTag("slider_${RowIds.BRIGHTNESS}")
            .assertRangeInfoEquals(ProgressBarRangeInfo(percent, 0f..100f))
    }

    fun assertVolumeLevelDisplayed(value: Int, max: Int) {
        panel.composeRule.onNodeWithText("$value/$max").assertIsDisplayed()
    }

    fun assertVolumeLevelAbsent(value: Int, max: Int) {
        panel.composeRule.onNodeWithText("$value/$max").assertDoesNotExist()
    }

    fun assertExactlyNineNumberedRowsAndTwoSectionHeaders() {
        panel.composeRule.onNodeWithText(panel.string(R.string.section_display).uppercase())
            .assertIsDisplayed()

        ORDER.forEachIndexed { index, rowId ->
            assertRowSelected(rowId)
            val label = "${index + 1} ${panel.string(LABEL_RES_IDS[index])}"
            panel.composeRule.onNodeWithText(label).assertIsDisplayed()
            if (rowId == RowIds.PROFILE) {
                panel.composeRule.onNodeWithText(panel.string(R.string.section_sound).uppercase())
                    .assertIsDisplayed()
            }
            if (index < ORDER.lastIndex) {
                panel.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
            }
        }

        panel.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        assertRowSelected(RowIds.BRIGHTNESS)

        pressNumberShortcut(0)
        assertRowSelected(RowIds.BRIGHTNESS)
    }

    private companion object {
        /** The panel body is exactly these nine rows, in production order. */
        val ORDER = listOf(
            RowIds.BRIGHTNESS,
            RowIds.ROTATE,
            RowIds.FLASHLIGHT,
            RowIds.PROFILE,
            RowIds.DND,
            RowIds.VOLUME_MEDIA,
            RowIds.VOLUME_CALL,
            RowIds.VOLUME_NOTIFICATION,
            RowIds.VOLUME_ALARM,
        )

        val LABEL_RES_IDS = listOf(
            R.string.row_brightness,
            R.string.row_auto_rotate,
            R.string.row_flashlight,
            R.string.row_profile,
            R.string.row_dnd,
            R.string.row_volume_media,
            R.string.row_volume_call,
            R.string.row_volume_notification,
            R.string.row_volume_alarm,
        )
    }
}
