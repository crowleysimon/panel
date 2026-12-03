package com.crowleysimon.panel

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.AudioOps
import com.crowleysimon.panel.settings.DndOps
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.RingerMode
import com.crowleysimon.panel.settings.TorchOps
import com.crowleysimon.panel.settings.VolumeStream
import com.crowleysimon.panel.testing.FakeAudioOps
import com.crowleysimon.panel.testing.FakeDndOps
import com.crowleysimon.panel.testing.FakeTorchOps
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.pressHardwareKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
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

/**
 * The quick-settings rows that the panel exists for, driven by hardware keys.
 *
 * `PanelKeyFlowTest` pins brightness, auto-rotate and the DND number shortcut.
 * The rest of the nine rows — the torch, the ringer profile, the four volume
 * streams — had no test that reached the platform ops at all, and neither did
 * the way a row refuses: without the Do-Not-Disturb grant the row must open the
 * grant rather than silently do nothing, and on a phone with no torch the row
 * must say why.
 *
 * The rows are the ones `SettingsController.buildSections` returns, so the
 * numbers in [ORDER] are the production order rather than a guess.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class QuickSettingsRowsFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @Inject
    lateinit var audio: AudioOps

    @Inject
    lateinit var torch: TorchOps

    @Inject
    lateinit var dnd: DndOps

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context().getString(id)

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun leaveSetup() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
    }

    /** Opens the page and walks down to [rowId] with the real D-pad. */
    private fun openQuickSettingsAt(rowId: String) {
        leaveSetup()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")
        repeat(ORDER.indexOf(rowId)) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        // The list-focus wait above cannot say which row is selected; assert the
        // selection so a mis-ordered walk fails here rather than in the row action.
        composeRule.onNodeWithTag("row_$rowId").assertIsSelected()
    }

    /**
     * A pause/resume, which is what re-reads the rows. Needed whenever a fake is
     * re-armed *after* the activity started: the rows are built on `onStart`, so
     * a value changed later is only visible after the production refresh trigger.
     */
    private fun resumePanel() {
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    @Test
    fun theTorchRowTurnsTheLightOnAndOff() {
        val platform = torch as FakeTorchOps
        assertFalse(platform.on)
        openQuickSettingsAt(RowIds.FLASHLIGHT)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertTrue("the row must reach the torch the graph bound", platform.on)
        // The row refreshes from the platform, so the page it is on is unchanged
        // and the row is still the focused one.
        composeRule.onNode(hasTestTag("row_${RowIds.FLASHLIGHT}")).assertIsDisplayed()
        composeRule.onAllNodesWithText("3 Flashlight").onFirst().assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertFalse(platform.on)
    }

    @Test
    fun aPhoneWithoutATorchSaysSoOnTheRow() {
        (torch as FakeTorchOps).avail = false
        resumePanel()
        openQuickSettingsAt(RowIds.FLASHLIGHT)

        composeRule.onNode(
            hasTestTag("row_${RowIds.FLASHLIGHT}") and
                hasText(string(R.string.reason_torch_unavailable)),
        ).assertIsDisplayed()
    }

    @Test
    fun everyVolumeStreamStepsThroughTheRealAudioOps() {
        val platform = audio as FakeAudioOps
        // The fake happens to start the alarm stream at its ceiling, which would
        // make "steps up" untestable rather than wrong.
        platform.vols[VolumeStream.ALARM] = 3
        val streams = listOf(
            RowIds.VOLUME_MEDIA to VolumeStream.MEDIA,
            RowIds.VOLUME_CALL to VolumeStream.CALL,
            RowIds.VOLUME_NOTIFICATION to VolumeStream.NOTIFICATION,
            RowIds.VOLUME_ALARM to VolumeStream.ALARM,
        )
        leaveSetup()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")

        // The four volume rows are consecutive, so the walk is one step each, and
        // the selection assertion below catches a mis-ordered page (the list-focus
        // wait it replaces only proved the list was live).
        var walked = 0
        for ((rowId, stream) in streams) {
            repeat(ORDER.indexOf(rowId) - walked) {
                composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
            }
            walked = ORDER.indexOf(rowId)
            composeRule.onNodeWithTag("row_$rowId").assertIsSelected()
            val before = platform.volume(stream)
            composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertEquals("$rowId must step up", before + 1, platform.volume(stream))
            composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
            assertEquals("$rowId must step back", before, platform.volume(stream))
        }
    }

    @Test
    fun aVolumeStreamStopsAtItsCeilingInsteadOfGoingPastIt() {
        val platform = audio as FakeAudioOps
        val max = platform.maxes.getValue(VolumeStream.MEDIA)
        platform.vols[VolumeStream.MEDIA] = max
        openQuickSettingsAt(RowIds.VOLUME_MEDIA)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)

        assertEquals(max, platform.volume(VolumeStream.MEDIA))
    }

    @Test
    fun theProfileRowCyclesTheRingerModeAndWraps() {
        val platform = audio as FakeAudioOps
        assertEquals(RingerMode.RING, platform.ringerMode())
        openQuickSettingsAt(RowIds.PROFILE)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(RingerMode.VIBRATE, platform.ringerMode())
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(RingerMode.RING, platform.ringerMode())
        // Left from the first entry wraps round to the last.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(RingerMode.SILENT, platform.ringerMode())
    }

    @Test
    fun withoutTheDndGrantTheRowOpensTheGrantInsteadOfPretending() {
        (dnd as FakeDndOps).access = false
        resumePanel()
        openQuickSettingsAt(RowIds.DND)

        composeRule.onNode(
            hasTestTag("row_${RowIds.DND}") and hasText(string(R.string.reason_needs_dnd_access)),
        ).assertIsDisplayed()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, nextAppIntent()?.action)
        assertFalse("nothing may be switched without the grant", (dnd as FakeDndOps).active)
    }

    @Test
    fun withTheDndGrantTheSameRowNowToggles() {
        openQuickSettingsAt(RowIds.DND)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertTrue((dnd as FakeDndOps).active)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertFalse((dnd as FakeDndOps).active)
    }

    private fun nextAppIntent(): Intent? {
        var started: Intent? = null
        composeRule.runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    private companion object {
        /** The panel body is exactly these nine rows, in this order. */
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
    }
}
