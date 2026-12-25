package com.crowleysimon.panel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.settings.AudioOps
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SystemSettingsOps
import com.crowleysimon.panel.settings.VolumeStream
import com.crowleysimon.panel.testing.FakeAudioOps
import com.crowleysimon.panel.testing.FakeSystemSettingsOps
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.layouts.BindingWidth200Robot
import com.crowleysimon.panel.testing.robots.layouts.BindingWidthRow
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Clock
import javax.inject.Inject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The binding 200 dp width, densest page first: `TargetLayoutFlowTest` runs
 * `w270dp-h480dp`, but the family's hardware binds at 200 dp (F25), where a
 * row's content box is only 168 dp wide. This class walks the Quick settings
 * page (nine numbered rows pairing a label with a live value), the
 * Notifications page and the pushed Settings screen at `w200dp-h480dp` and
 * asserts each numbered label, value and option pill *renders* — displayed on
 * one line, not wrapped or ellipsized — and that the hint bar stays pinned to
 * the bottom.
 *
 * The one-line half needs native graphics: Robolectric's legacy text metrics
 * are degenerate (see `TargetLayoutFlowTest`), so wrapping there would measure
 * the harness, not the layout. `TextLayoutResult` is fetched through each
 * node's semantics, so a line that wraps inside its constrained bounds is
 * visible to the assertion.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w200dp-h480dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BindingWidth200FlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val panel = PanelActivityRobot()

    private val robot = BindingWidth200Robot(panel)

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var clock: Clock

    @Inject
    lateinit var audio: AudioOps

    @Inject
    lateinit var system: SystemSettingsOps

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context().getString(id)

    private fun leaveSetup() {
        robot.leaveSetup(string(R.string.title_notifications))
    }

    private fun openQuickSettings() {
        robot.openQuickSettings()
    }

    /** The Quick settings rows exactly as `SettingsController.buildSections` orders them. */
    private fun quickSettingRows(): List<BindingWidthRow> {
        val volumes = audio as FakeAudioOps
        val brightness = (system as FakeSystemSettingsOps).pct
        fun volumeDisplay(stream: VolumeStream) =
            "${volumes.volume(stream)}/${volumes.maxVolume(stream)}"
        return listOf(
            BindingWidthRow(RowIds.BRIGHTNESS, "1 ${string(R.string.row_brightness)}", "$brightness%"),
            BindingWidthRow(RowIds.ROTATE, "2 ${string(R.string.row_auto_rotate)}"),
            BindingWidthRow(RowIds.FLASHLIGHT, "3 ${string(R.string.row_flashlight)}"),
            BindingWidthRow(
                RowIds.PROFILE,
                "4 ${string(R.string.row_profile)}",
                options = listOf(
                    string(R.string.row_profile_ring),
                    string(R.string.row_profile_vibrate),
                    string(R.string.row_profile_silent),
                ),
            ),
            BindingWidthRow(RowIds.DND, "5 ${string(R.string.row_dnd)}"),
            BindingWidthRow(
                RowIds.VOLUME_MEDIA,
                "6 ${string(R.string.row_volume_media)}",
                volumeDisplay(VolumeStream.MEDIA),
            ),
            BindingWidthRow(
                RowIds.VOLUME_CALL,
                "7 ${string(R.string.row_volume_call)}",
                volumeDisplay(VolumeStream.CALL),
            ),
            BindingWidthRow(
                RowIds.VOLUME_NOTIFICATION,
                "8 ${string(R.string.row_volume_notification)}",
                volumeDisplay(VolumeStream.NOTIFICATION),
            ),
            BindingWidthRow(
                RowIds.VOLUME_ALARM,
                "9 ${string(R.string.row_volume_alarm)}",
                volumeDisplay(VolumeStream.ALARM),
            ),
        )
    }

    /** The pushed Settings screen's rows, in `SettingsScreen` order. */
    private fun settingsRows(): List<BindingWidthRow> = listOf(
        BindingWidthRow(
            RowIds.THEME,
            "1 ${string(R.string.row_theme)}",
            options = listOf(
                string(R.string.theme_system),
                string(R.string.theme_light),
                string(R.string.theme_dark),
            ),
        ),
        BindingWidthRow(
            RowIds.HINT_STYLE,
            "2 ${string(R.string.row_hint_bar_style)}",
            options = listOf(
                string(R.string.hint_style_default),
                string(R.string.hint_style_compact),
                string(R.string.hint_style_off),
            ),
        ),
        BindingWidthRow(RowIds.JUMP_WIFI, "3 ${string(R.string.row_jump_wifi)}"),
        BindingWidthRow(RowIds.JUMP_BLUETOOTH, "4 ${string(R.string.row_jump_bluetooth)}"),
        BindingWidthRow(RowIds.JUMP_AIRPLANE, "5 ${string(R.string.row_jump_airplane)}"),
        BindingWidthRow(RowIds.JUMP_BATTERY, "6 ${string(R.string.row_jump_battery)}"),
        BindingWidthRow(RowIds.PANEL_SETUP, "7 ${string(R.string.row_open_panel_setup)}"),
    )

    private fun item(key: String, title: String) = NotificationItem(
        key = key,
        appName = APP_NAME,
        icon = null,
        title = title,
        body = "body of $title",
        postTime = clock.millis(),
    )

    @Test
    fun theQuickSettingsWalkWorksAtTheBindingWidth() {
        leaveSetup()
        openQuickSettings()

        robot.walkAssertingEachRowRenders(quickSettingRows())

        robot.assertHintBarPinned(string(R.string.common_settings))
    }

    @Test
    fun theNotificationsWalkWorksAtTheBindingWidth() {
        leaveSetup()
        robot.grantListenerAccess(INTERCEPTOR_CLASS)
        robot.seed(repository, item("a", ALPHA), item("b", BETA))
        robot.awaitNotificationFocus("a")

        robot.assertNotificationSelected("a")
        robot.assertRendersOnOneLine("1 $ALPHA")
        robot.moveDown()
        robot.assertNotificationSelected("b")
        robot.assertRendersOnOneLine("2 $BETA")

        // At the binding width the bar stacks one hint per row; every hint that
        // applies to the focused row must still be on screen, not squeezed off it...
        robot.assertNotificationHintsDisplayed(
            string(R.string.hint_dismiss),
            string(R.string.key_call),
            string(R.string.common_settings),
        )
        robot.assertUndoHintAbsent(string(R.string.hint_undo))

        // ...and pinned to the bottom.
        robot.assertHintBarPinned(string(R.string.common_settings))
    }

    @Test
    fun thePushedSettingsWalkWorksAtTheBindingWidth() {
        leaveSetup()
        openQuickSettings()
        robot.openSettings()
        robot.settleTransition(string(R.string.title_quick_settings))

        robot.walkAssertingEachRowRenders(settingsRows())

        robot.assertHintBarPinned(string(R.string.common_close))
    }

    /**
     * The binding-width guard must not change the wider family widths: at the
     * default test size the option pills keep the kit's 12 dp horizontal
     * padding. The gap between two adjacent option labels is twice the pill
     * padding plus the row's 8 dp arrangement spacing — 32 dp with the kit's
     * padding and only 24 dp if the 200 dp tightening leaked to every width.
     */
    @Test
    @Config(qualifiers = "w360dp-h800dp")
    fun theChoicePillsKeepTheirDesignedPaddingAtTheWiderFamilyWidths() {
        leaveSetup()
        robot.openSettings()

        robot.assertChoicePillsKeepDesignedPadding(
            string(R.string.theme_system),
            string(R.string.theme_light),
        )
    }

    private companion object {
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
        const val APP_NAME = "ProbeApp"
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
    }
}
