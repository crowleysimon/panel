package com.crowleysimon.panel.testing.robots.quicksettings

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.SettingsSection
import com.crowleysimon.panel.testing.robots.ScreenRobot
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.ui.screens.quicksettings.QuickSettingsBody

class QuickSettingsBodyRobot(harness: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(harness) {
    fun showBody(
        content: List<SettingsSection>,
        onRowAction: (RowAction) -> Unit = {},
        selectedIndex: Int = 0,
        onSelectedIndexChange: (Int) -> Unit = {},
    ) {
        driver.setContent {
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

    fun assertSliderValuesDisplayed(vararg values: String) {
        values.forEach { assertTextDisplayed(it) }
    }

    fun assertSectionsLabelsAndNumberedTitlesDisplayed() {
        driver.withCompose {
            onNodeWithText("Display", ignoreCase = true).assertIsDisplayed()
            onNodeWithText("Sound", ignoreCase = true).assertIsDisplayed()
            onNodeWithText("1 Brightness").assertIsDisplayed()
            onNodeWithText("4 Do Not Disturb").assertIsDisplayed()
        }
    }

    fun adjustFocusedSliderLeft() = pressedKey(Key.DirectionLeft)

    fun activateFocusedToggle() = pressedKey(Key.DirectionCenter)

    fun selectAndActivateFourthRow() = pressedKey(Key.Four)

    fun tapRow(rowId: String) = clickTag("row_$rowId")

    fun moveSelectionDown() = pressedKey(Key.DirectionDown)
}
