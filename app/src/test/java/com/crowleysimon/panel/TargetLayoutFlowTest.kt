package com.crowleysimon.panel

import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.layouts.TargetLayoutRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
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
    val panel = PanelActivityRobot()

    private val robot = TargetLayoutRobot(panel)

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun string(id: Int): String =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>().getString(id)

    @Test
    fun theQuickSettingsWalkWorksAtTheTargetWidth() {
        robot.leaveSetup(string(R.string.title_notifications))

        robot.openQuickSettings()

        robot.walkQuickSettings(ORDER, LABELS)

        robot.assertContextualHintBarPinned(
            string(R.string.common_other_page),
            string(R.string.hint_change),
            string(R.string.common_settings),
        )

        // ...and the slider value beside its label renders.
        robot.selectBrightnessWithNumberKey()
        robot.assertBrightnessValueDisplayed()
    }

    private companion object {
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
