package com.crowleysimon.panel

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * F11: the family's target width. Every other flow test declares
 * `w360dp-h800dp`; the real Doov is ~270×360 dp usable, so this class runs the
 * keypad walk at `w270dp-h480dp` and asserts the page is still usable — every
 * numbered row reaches its label, the slider value renders, and the hint bar is
 * still pinned to the bottom (the short-screen failure mode §13 records).
 *
 * Harness limit (recorded on the row): Robolectric's text measurement gives
 * `Text` nodes degenerate intrinsic widths, so a per-element width assertion
 * measures the harness rather than the layout; horizontal clipping stays on the
 * device checklist.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h480dp")
class TargetLayoutFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun string(id: Int): String =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>().getString(id)

    @Test
    fun theQuickSettingsWalkWorksAtTheTargetWidth() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")

        // Walking all nine: the selected row is scrolled into view and its label
        // renders without being clipped away.
        ORDER.forEachIndexed { index, rowId ->
            composeRule.onNodeWithTag("row_$rowId").assertIsSelected()
            composeRule.onNodeWithText(LABELS[index]).assertIsDisplayed()
            if (index < ORDER.lastIndex) {
                composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
            }
        }

        // The contextual change hint wraps the bar onto two rows at this
        // width, so measure the bottom row's global hint rather than Call.
        composeRule.onNodeWithText(string(R.string.common_other_page)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.hint_change)).assertIsDisplayed()
        val rootBottom = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        val hintBottom = composeRule.onNodeWithText(string(R.string.common_settings))
            .fetchSemanticsNode().boundsInRoot.bottom
        val gap = rootBottom - hintBottom
        assertTrue("the hint bar must stay pinned (gap was $gap)", gap in 0f..MAX_HINT_GAP_PX)

        // ...and the slider value beside its label renders.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_1)
        composeRule.onNodeWithText("50%").assertIsDisplayed()
    }

    private companion object {
        const val MAX_HINT_GAP_PX = 32f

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

        val LABELS = listOf(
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
