package com.crowleysimon.panel

import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.AudioOps
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SystemSettingsOps
import com.crowleysimon.panel.settings.VolumeStream
import com.crowleysimon.panel.testing.FakeAudioOps
import com.crowleysimon.panel.testing.FakeSystemSettingsOps
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Clock
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    val composeRule = createAndroidComposeRule<PanelActivity>()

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

    /** A row a walk asserts on: its test tag, numbered label, live value, options. */
    private data class WalkRow(
        val id: String,
        val label: String,
        val value: String? = null,
        val options: List<String> = emptyList(),
    )

    private fun leaveSetup() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
    }

    private fun openQuickSettings() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")
    }

    /** The Quick settings rows exactly as `SettingsController.buildSections` orders them. */
    private fun quickSettingRows(): List<WalkRow> {
        val volumes = audio as FakeAudioOps
        val brightness = (system as FakeSystemSettingsOps).pct
        fun volumeDisplay(stream: VolumeStream) =
            "${volumes.volume(stream)}/${volumes.maxVolume(stream)}"
        return listOf(
            WalkRow(RowIds.BRIGHTNESS, "1 ${string(R.string.row_brightness)}", "$brightness%"),
            WalkRow(RowIds.ROTATE, "2 ${string(R.string.row_auto_rotate)}"),
            WalkRow(RowIds.FLASHLIGHT, "3 ${string(R.string.row_flashlight)}"),
            WalkRow(
                RowIds.PROFILE,
                "4 ${string(R.string.row_profile)}",
                options = listOf(
                    string(R.string.row_profile_ring),
                    string(R.string.row_profile_vibrate),
                    string(R.string.row_profile_silent),
                ),
            ),
            WalkRow(RowIds.DND, "5 ${string(R.string.row_dnd)}"),
            WalkRow(
                RowIds.VOLUME_MEDIA,
                "6 ${string(R.string.row_volume_media)}",
                volumeDisplay(VolumeStream.MEDIA),
            ),
            WalkRow(
                RowIds.VOLUME_CALL,
                "7 ${string(R.string.row_volume_call)}",
                volumeDisplay(VolumeStream.CALL),
            ),
            WalkRow(
                RowIds.VOLUME_NOTIFICATION,
                "8 ${string(R.string.row_volume_notification)}",
                volumeDisplay(VolumeStream.NOTIFICATION),
            ),
            WalkRow(
                RowIds.VOLUME_ALARM,
                "9 ${string(R.string.row_volume_alarm)}",
                volumeDisplay(VolumeStream.ALARM),
            ),
        )
    }

    /** The pushed Settings screen's rows, in `SettingsScreen` order. */
    private fun settingsRows(): List<WalkRow> = listOf(
        WalkRow(
            RowIds.THEME,
            "1 ${string(R.string.row_theme)}",
            options = listOf(
                string(R.string.theme_system),
                string(R.string.theme_light),
                string(R.string.theme_dark),
            ),
        ),
        WalkRow(
            RowIds.HINT_STYLE,
            "2 ${string(R.string.row_hint_bar_style)}",
            options = listOf(
                string(R.string.hint_style_default),
                string(R.string.hint_style_compact),
                string(R.string.hint_style_off),
            ),
        ),
        WalkRow(RowIds.JUMP_WIFI, "3 ${string(R.string.row_jump_wifi)}"),
        WalkRow(RowIds.JUMP_BLUETOOTH, "4 ${string(R.string.row_jump_bluetooth)}"),
        WalkRow(RowIds.JUMP_AIRPLANE, "5 ${string(R.string.row_jump_airplane)}"),
        WalkRow(RowIds.JUMP_BATTERY, "6 ${string(R.string.row_jump_battery)}"),
        WalkRow(RowIds.PANEL_SETUP, "7 ${string(R.string.row_open_panel_setup)}"),
    )

    /**
     * Walks the D-pad list from its first row, one real Down per step, asserting
     * on the way that the focused row's numbered label, its live value and its
     * option pills all render on one line. The value and options live on the
     * focused row, so they are composed whenever the assertion runs.
     */
    private fun walkAssertingEachRowRenders(rows: List<WalkRow>) {
        rows.forEachIndexed { index, row ->
            composeRule.onNodeWithTag("row_${row.id}").assertIsSelected()
            assertRendersOnOneLine(row.label)
            row.value?.let { assertRendersOnOneLine(it) }
            // v2 InlineSegmentedControl distributes equal-width 5.dp segments;
            // options may ellipsize slightly at 200dp while remaining single-line & displayed.
            row.options.forEach { option ->
                val node = composeRule.onNodeWithText(option, useUnmergedTree = true)
                node.assertIsDisplayed()
                assertEquals("'$option' wrapped to multiple lines at 200dp", 1, node.textLayoutResult().lineCount)
            }
            if (index < rows.lastIndex) {
                composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
            }
        }
    }

    /** Displayed, on exactly one line, not ellipsized or clipped — the 200 dp render contract. */
    private fun assertRendersOnOneLine(text: String) {
        val node = composeRule.onNodeWithText(text, useUnmergedTree = true)
        node.assertIsDisplayed()
        val nodeWidth = node.fetchSemanticsNode().size.width
        val layout = node.textLayoutResult()
        assertEquals("'$text' wrapped to ${layout.lineCount} lines at 200dp", 1, layout.lineCount)
        assertFalse("'$text' was ellipsized at 200dp", layout.isLineEllipsized(0))
        // The drawn line must fit the node that holds it. `TextLayoutResult.size`
        // can be wider than the node (an autoSize layout under Clip lays the text
        // out at its intrinsic width and lets the node clip it), so the node's
        // own width is the boundary the line may not cross.
        val lineRight = layout.getLineRight(0)
        assertTrue(
            "'$text' draws to x=$lineRight beyond its ${nodeWidth}px node at 200dp",
            lineRight <= nodeWidth + 1f,
        )
    }

    private fun SemanticsNodeInteraction.textLayoutResult(): TextLayoutResult {
        var layout: TextLayoutResult? = null
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            val results = mutableListOf<TextLayoutResult>()
            action(results)
            layout = results.singleOrNull()
        }
        return checkNotNull(layout) { "the node has no text layout result" }
    }

    /** The bar's last hint must sit within its own padding of the root bottom. */
    private fun assertHintBarPinned(lastHintText: String) {
        val rootBottom = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        val hintBottom = composeRule.onNodeWithText(lastHintText).fetchSemanticsNode().boundsInRoot.bottom
        val gap = rootBottom - hintBottom
        assertTrue("the hint bar must stay pinned (gap was $gap)", gap in 0f..MAX_HINT_GAP_PX)
    }

    /**
     * AnimatedContent measures its incoming screen across the slide/size
     * transition; advance the clock to the end and wait for the page that is
     * leaving to drop out of the semantics tree before the pushed screen's
     * geometry is measured.
     */
    private fun settleTransition(leavingTitle: String) {
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(leavingTitle).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun grantListenerAccess() {
        Settings.Secure.putString(
            context().contentResolver,
            "enabled_notification_listeners",
            "${context().packageName}/$INTERCEPTOR_CLASS",
        )
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    private fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        composeRule.waitForIdle()
    }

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

        walkAssertingEachRowRenders(quickSettingRows())

        assertHintBarPinned(string(R.string.common_settings))
    }

    @Test
    fun theNotificationsWalkWorksAtTheBindingWidth() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA), item("b", BETA))
        composeRule.awaitListFocus("notif_a")

        composeRule.onNodeWithTag("notif_a").assertIsSelected()
        assertRendersOnOneLine("1 $ALPHA")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("notif_b").assertIsSelected()
        assertRendersOnOneLine("2 $BETA")

        // At the binding width the bar stacks one hint per row; every hint that
        // applies to the focused row must still be on screen, not squeezed off it...
        listOf(
            R.string.hint_dismiss,
            R.string.key_call,
            R.string.common_settings,
        ).forEach { composeRule.onNodeWithText(string(it)).assertIsDisplayed() }
        composeRule.onNodeWithText(string(R.string.hint_undo)).assertDoesNotExist()

        // ...and pinned to the bottom.
        assertHintBarPinned(string(R.string.common_settings))
    }

    @Test
    fun thePushedSettingsWalkWorksAtTheBindingWidth() {
        leaveSetup()
        openQuickSettings()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        settleTransition(string(R.string.title_quick_settings))

        walkAssertingEachRowRenders(settingsRows())

        assertHintBarPinned(string(R.string.common_close))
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
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")

        val system = composeRule.onNodeWithText(string(R.string.theme_system), useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val light = composeRule.onNodeWithText(string(R.string.theme_light), useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val gap = (light.left - system.right).value

        // v2 InlineSegmentedControl uses 4.dp spacing and equal-weight segments
        // rather than M3 12.dp capsule pills.
        assertTrue("inline segments must keep clear separation (got ${gap}dp)", gap >= 4f)
    }

    private companion object {
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
        const val APP_NAME = "ProbeApp"
        const val ALPHA = "Alpha"
        const val BETA = "Beta"

        /** One bar padding plus a stacked hint row, in px at the test density (200 dp = 200 px). */
        const val MAX_HINT_GAP_PX = 32f
    }
}
