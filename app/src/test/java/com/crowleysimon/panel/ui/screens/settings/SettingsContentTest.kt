package com.crowleysimon.panel.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.ChoiceRow
import com.crowleysimon.panel.settings.JumpRow
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.RowIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val rows = listOf(
        ChoiceRow(
            RowIds.THEME,
            R.string.row_theme,
            listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark),
            0,
        ),
        JumpRow(RowIds.JUMP_WIFI, R.string.row_jump_wifi),
    )

    private fun content(onRowAction: (RowAction) -> Unit = {}, selectedIndex: Int = 0) {
        composeRule.setContent {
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

    @Test
    fun rowsRenderWithNumberedPrefixes() {
        content()
        composeRule.onNodeWithText("1 Theme").assertIsDisplayed()
        composeRule.onNodeWithText("2 Wi-Fi").assertIsDisplayed()
    }

    @Test
    fun rightOnChoiceCyclesAndTapOnJumpActivates() {
        val actions = mutableListOf<RowAction>()
        content(onRowAction = { actions += it })
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.onNodeWithTag("row_${RowIds.JUMP_WIFI}").performClick()
        assertEquals(
            listOf<RowAction>(
                RowAction.Cycle(RowIds.THEME, 1),
                RowAction.Activate(RowIds.JUMP_WIFI),
            ),
            actions,
        )
    }

    /**
     * The screen hands this content `Modifier.weight(1f)` so the HintBar below
     * pins to the bottom. Dropping the modifier leaves the bar floating above
     * dead space (Qin F22Pro, 2026-10-04); this guards the wiring.
     */
    @Test
    fun theContentFillsItsWeightedSlotSoAFollowingBarPinsToTheBottom() {
        composeRule.setContent {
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
        val gap = composeRule.onRoot().getBoundsInRoot().bottom -
            composeRule.onNodeWithTag("bar").getBoundsInRoot().bottom
        assertTrue("the bar must pin to the root bottom (gap=$gap)", gap < 8.dp)
    }
}
