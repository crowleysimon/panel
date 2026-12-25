package com.crowleysimon.panel.testing.robots.quicksettings

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.up
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.ScreenRobot

/** Hardware actions and Compose observations for the production quick-settings page. */
class QuickSettingsRobot(panel: PanelActivityRobot) : ScreenRobot<PanelActivityRobot>(panel) {
    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context().getString(id)

    fun leaveSetup() {
        driver.hardwareKey(KeyEvent.KEYCODE_BACK)
        driver.withCompose {
            onAllNodesWithText(string(R.string.title_notifications)).onFirst()
                .assertIsDisplayed()
        }
    }

    /** Opens quick settings and retains the original focused-list wait boundary. */
    fun openQuickSettings() {
        driver.hardwareKey(KeyEvent.KEYCODE_CALL)
        driver.awaitListFocus("row_${RowIds.BRIGHTNESS}")
    }

    /** Opens the page and walks down to [rowId] with the real D-pad. */
    fun openQuickSettingsAt(rowId: String) {
        leaveSetup()
        openQuickSettings()
        walkToRow(rowId)
    }

    /** Walks between known rows, preserving one down/up dispatch and idle per step. */
    fun walkToRow(rowId: String, fromRowId: String = RowIds.BRIGHTNESS) {
        repeat(ORDER.indexOf(rowId) - ORDER.indexOf(fromRowId)) {
            driver.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        }
        driver.assertTagSelected("row_$rowId")
    }

    /** A pause/resume re-reads the rows through onStart -> SettingsController.refresh. */
    fun resumePanel() {
        driver.moveActivityTo(Lifecycle.State.CREATED)
        driver.moveActivityTo(Lifecycle.State.RESUMED)
        driver.waitForIdle()
    }

    /** Keeps the original Compose idle after a production platform callback or broadcast. */
    fun awaitQuickSettingsRefresh() {
        driver.waitForIdle()
    }

    fun increaseSelectedRow() {
        driver.hardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    }

    fun decreaseSelectedRow() {
        driver.hardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
    }

    fun activateSelectedRow() {
        driver.hardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
    }

    fun pressNumberShortcut(number: Int) {
        driver.hardwareKey(KeyEvent.KEYCODE_0 + number)
    }

    fun holdIncrease(repeats: Int) {
        driver.heldHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT, repeats)
    }

    fun tapRow(rowId: String) {
        driver.clickTag("row_$rowId")
    }

    fun dragBrightnessSliderOneStep() {
        driver.withCompose {
            onNodeWithTag("slider_${RowIds.BRIGHTNESS}").performTouchInput {
                down(center)
                moveTo(center + Offset(width * 0.12f, 0f))
                up()
            }
        }
    }

    fun nextAppStartedIntentOnUiThread(): Intent? {
        var started: Intent? = null
        runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    fun assertRowSelected(rowId: String) {
        driver.assertTagSelected("row_$rowId")
    }

    fun assertRowDisplayed(rowId: String) {
        driver.assertTagDisplayed("row_$rowId")
    }

    fun assertTorchUnavailableDisplayed() {
        driver.assertTextDisplayed(string(R.string.reason_torch_unavailable))
    }

    fun assertTorchUnavailableDisplayedOnRow() {
        driver.withCompose {
            onNode(
                hasTestTag("row_${RowIds.FLASHLIGHT}") and
                    hasText(string(R.string.reason_torch_unavailable)),
            ).assertIsDisplayed()
        }
    }

    fun assertDndAccessRequiredDisplayedOnRow() {
        driver.withCompose {
            onNode(
                hasTestTag("row_${RowIds.DND}") and
                    hasText(string(R.string.reason_needs_dnd_access)),
            ).assertIsDisplayed()
        }
    }

    fun assertFlashlightLabelDisplayed() {
        driver.assertTextDisplayed("3 Flashlight")
    }

    fun assertFirstFlashlightLabelDisplayed() {
        driver.withCompose {
            onAllNodesWithText("3 Flashlight").onFirst().assertIsDisplayed()
        }
    }

    fun assertBrightnessPercentageDisplayed(percent: Int) {
        driver.assertTextDisplayed("$percent%")
    }

    fun assertBrightnessPercentageAbsent(percent: Int) {
        driver.assertTextAbsent("$percent%")
    }

    fun assertBrightnessSliderValue(percent: Float) {
        driver.withCompose {
            onNodeWithTag("slider_${RowIds.BRIGHTNESS}")
                .assertRangeInfoEquals(ProgressBarRangeInfo(percent, 0f..100f))
        }
    }

    fun assertVolumeLevelDisplayed(value: Int, max: Int) {
        driver.assertTextDisplayed("$value/$max")
    }

    fun assertVolumeLevelAbsent(value: Int, max: Int) {
        driver.assertTextAbsent("$value/$max")
    }

    fun assertExactlyNineNumberedRowsAndTwoSectionHeaders() {
        driver.assertTextDisplayed(string(R.string.section_display).uppercase())

        ORDER.forEachIndexed { index, rowId ->
            driver.assertTagSelected("row_$rowId")
            driver.assertTextDisplayed(NUMBERED_LABELS[index])
            if (rowId == RowIds.PROFILE) {
                driver.assertTextDisplayed(string(R.string.section_sound).uppercase())
            }
            if (index < ORDER.lastIndex) {
                driver.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
            }
        }

        driver.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        driver.assertTagSelected("row_${RowIds.BRIGHTNESS}")

        pressNumberShortcut(0)
        driver.assertTagSelected("row_${RowIds.BRIGHTNESS}")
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

        /** The nine numbered labels the page must render, in production order. */
        val NUMBERED_LABELS = listOf(
            "1 Brightness",
            "2 Auto-rotate",
            "3 Flashlight",
            "4 Profile",
            "5 Do Not Disturb",
            "6 Media volume",
            "7 Call volume",
            "8 Notification volume",
            "9 Alarm volume",
        )
    }
}
