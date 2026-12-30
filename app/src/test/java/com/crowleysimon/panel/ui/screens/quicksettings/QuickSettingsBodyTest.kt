package com.crowleysimon.panel.ui.screens.quicksettings

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsSection
import com.crowleysimon.panel.settings.SliderRow
import com.crowleysimon.panel.settings.ToggleRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QuickSettingsBodyTest {

    @get:Rule
    val composeRule = createComposeRule()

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
        composeRule.setContent {
            MaterialTheme {
                QuickSettingsBody(
                    sections = content,
                    selectedIndex = selectedIndex,
                    onSelectedIndexChange = onSelectedIndexChange,
                    onRowAction = onRowAction,
                )
            }
        }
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
        composeRule.onNodeWithText("36%").assertIsDisplayed()
        composeRule.onNodeWithText("4/15").assertIsDisplayed()
        composeRule.onNodeWithText("15/15").assertIsDisplayed()
    }

    @Test
    fun sectionsLabelsAndNumberedTitlesRender() {
        body()
        composeRule.onNodeWithText("Display", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("Sound", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("1 Brightness").assertIsDisplayed()
        composeRule.onNodeWithText("4 Do Not Disturb").assertIsDisplayed()
    }

    @Test
    fun leftAdjustsTheFocusedSliderByOneStep() {
        val actions = mutableListOf<RowAction>()
        body(onRowAction = { actions += it })
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
        assertEquals(
            listOf(RowAction.Adjust(RowIds.BRIGHTNESS, -1)),
            actions,
        )
    }

    @Test
    fun centerActivatesTheFocusedToggle() {
        val actions = mutableListOf<RowAction>()
        body(onRowAction = { actions += it }, selectedIndex = 1)
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        assertEquals(listOf(RowAction.Toggle(RowIds.ROTATE)), actions)
    }

    @Test
    fun numberKeySelectsAndActivatesThatRow() {
        val actions = mutableListOf<RowAction>()
        body(onRowAction = { actions += it })
        composeRule.onRoot().performKeyInput { pressKey(Key.Four) }   // 4 = first row of section 2
        assertEquals(listOf(RowAction.Toggle(RowIds.DND)), actions)
    }

    @Test
    fun tappingARowFiresItsTapAction() {
        val actions = mutableListOf<RowAction>()
        body(onRowAction = { actions += it })
        composeRule.onNodeWithTag("row_${RowIds.DND}").performClick()
        assertEquals(listOf(RowAction.Toggle(RowIds.DND)), actions)
    }

    @Test
    fun downMovesSelectionThroughSections() {
        val moved = mutableListOf<Int>()
        body(onSelectedIndexChange = { moved += it })
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        assertEquals(listOf(1), moved)
    }
}
