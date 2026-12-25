package com.crowleysimon.panel.testing.robots.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.RowState
import com.crowleysimon.panel.testing.robots.ScreenRobot
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.ui.screens.settings.SettingsContent

/** Isolated SettingsContent fixtures, input actions, and weighted-layout measurements. */
class SettingsContentRobot(
    contentDriver: ScreenTestHarness,
) : ScreenRobot<ScreenTestHarness>(contentDriver) {

    fun render(
        rows: List<RowState>,
        onRowAction: (RowAction) -> Unit = {},
        selectedIndex: Int = 0,
    ) {
        driver.setContent {
            MaterialTheme {
                SettingsContent(
                    rows = rows,
                    selectedIndex = selectedIndex,
                    onSelectedIndexChange = {},
                    onRowAction = onRowAction,
                )
            }
        }
    }

    fun renderWithFollowingBar(rows: List<RowState>) {
        driver.setContent {
            MaterialTheme {
                Column(modifier = Modifier.fillMaxSize()) {
                    SettingsContent(
                        rows = rows,
                        selectedIndex = 0,
                        onSelectedIndexChange = {},
                        onRowAction = {},
                        modifier = Modifier.weight(1f),
                    )
                    Text("bar", modifier = Modifier.testTag("bar"))
                }
            }
        }
    }

    fun cycleChoiceForward() = pressedKey(Key.DirectionRight)

    fun tapRow(rowId: String) = clickTag("row_$rowId")

    /** Preserves the original clipped root/bar bounds calculation. */
    fun followingBarGap(): Dp = driver.withCompose {
        onRoot().getBoundsInRoot().bottom - onNodeWithTag("bar").getBoundsInRoot().bottom
    }
}
