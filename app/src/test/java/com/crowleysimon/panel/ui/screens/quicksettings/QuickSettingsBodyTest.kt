package com.crowleysimon.panel.ui.screens.quicksettings

import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsSection
import com.crowleysimon.panel.settings.SliderRow
import com.crowleysimon.panel.settings.ToggleRow
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.testing.robots.quicksettings.QuickSettingsBodyRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QuickSettingsBodyTest {

    @get:Rule
    val harness = ScreenTestHarness()

    private val robot = QuickSettingsBodyRobot(harness)

    private val sections = listOf(
        SettingsSection(
            title = R.string.section_display,
            rows = listOf(
                SliderRow(RowIds.BRIGHTNESS, R.string.row_brightness, 50, 100),
                ToggleRow(RowIds.ROTATE, R.string.row_auto_rotate, checked = true),
                ToggleRow(RowIds.FLASHLIGHT, R.string.row_flashlight, checked = false),
            ),
        ),
        SettingsSection(
            title = R.string.section_sound,
            rows = listOf(
                ToggleRow(RowIds.DND, R.string.row_dnd, checked = false),
                ToggleRow(RowIds.VOLUME_ALARM, R.string.row_volume_alarm, checked = false),
            ),
        ),
    )

    private fun body(
        content: List<SettingsSection> = sections,
        onRowAction: (RowAction) -> Unit = {},
        selectedIndex: Int = 0,
        onSelectedIndexChange: (Int) -> Unit = {},
    ) {
        robot.showBody(content, onRowAction, selectedIndex, onSelectedIndexChange)
    }

    @Test
    fun sliderRowsShowValueOverMaxExceptBrightness() {
        body(
            content = listOf(
                SettingsSection(
                    title = R.string.section_display,
                    rows = listOf(
                        SliderRow(RowIds.BRIGHTNESS, R.string.row_brightness, 36, 100),
                    ),
                ),
                SettingsSection(
                    title = R.string.section_sound,
                    rows = listOf(
                        SliderRow(RowIds.VOLUME_MEDIA, R.string.row_volume_media, 4, 15),
                        SliderRow(RowIds.VOLUME_ALARM, R.string.row_volume_alarm, 15, 15),
                    ),
                ),
            ),
        )
        robot.assertSliderValuesDisplayed("36%", "4/15", "15/15")
    }

    @Test
    fun sectionsLabelsAndNumberedTitlesRender() {
        body()
        robot.assertSectionsLabelsAndNumberedTitlesDisplayed()
    }

    @Test
    fun leftAdjustsTheFocusedSliderByOneStep() {
        val actions = mutableListOf<RowAction>()
        body(onRowAction = { actions += it })
        robot.adjustFocusedSliderLeft()
        assertEquals(
            listOf(RowAction.Adjust(RowIds.BRIGHTNESS, -1)),
            actions,
        )
    }

    @Test
    fun centerActivatesTheFocusedToggle() {
        val actions = mutableListOf<RowAction>()
        body(onRowAction = { actions += it }, selectedIndex = 1)
        robot.activateFocusedToggle()
        assertEquals(listOf(RowAction.Toggle(RowIds.ROTATE)), actions)
    }

    @Test
    fun numberKeySelectsAndActivatesThatRow() {
        val actions = mutableListOf<RowAction>()
        body(onRowAction = { actions += it })
        robot.selectAndActivateFourthRow()   // 4 = first row of section 2
        assertEquals(listOf(RowAction.Toggle(RowIds.DND)), actions)
    }

    @Test
    fun tappingARowFiresItsTapAction() {
        val actions = mutableListOf<RowAction>()
        body(onRowAction = { actions += it })
        robot.tapRow(RowIds.DND)
        assertEquals(listOf(RowAction.Toggle(RowIds.DND)), actions)
    }

    @Test
    fun downMovesSelectionThroughSections() {
        val moved = mutableListOf<Int>()
        body(onSelectedIndexChange = { moved += it })
        robot.moveSelectionDown()
        assertEquals(listOf(1), moved)
    }
}
