package com.crowleysimon.panel.ui.screens.settings

import androidx.compose.ui.unit.dp
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.ChoiceRow
import com.crowleysimon.panel.settings.JumpRow
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.testing.robots.settings.SettingsContentRobot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsContentTest {

    @get:Rule
    val screen = ScreenTestHarness()

    private val settings = SettingsContentRobot(screen)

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
        settings.render(rows, onRowAction, selectedIndex)
    }

    @Test
    fun rowsRenderWithNumberedPrefixes() {
        content()
        settings.assertTextDisplayed("1 Theme")
        settings.assertTextDisplayed("2 Wi-Fi")
    }

    @Test
    fun rightOnChoiceCyclesAndTapOnJumpActivates() {
        val actions = mutableListOf<RowAction>()
        content(onRowAction = { actions += it })
        settings.cycleChoiceForward()
        settings.tapRow(RowIds.JUMP_WIFI)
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
        settings.renderWithFollowingBar(rows)
        val gap = settings.followingBarGap()
        assertTrue("the bar must pin to the root bottom (gap=$gap)", gap < 8.dp)
    }
}
