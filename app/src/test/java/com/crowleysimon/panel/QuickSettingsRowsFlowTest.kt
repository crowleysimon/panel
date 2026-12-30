package com.crowleysimon.panel

import android.provider.Settings
import com.crowleysimon.panel.settings.AudioOps
import com.crowleysimon.panel.settings.DndOps
import com.crowleysimon.panel.settings.RingerMode
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.TorchOps
import com.crowleysimon.panel.settings.VolumeStream
import com.crowleysimon.panel.testing.FakeAudioOps
import com.crowleysimon.panel.testing.FakeDndOps
import com.crowleysimon.panel.testing.FakeTorchOps
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.QuickSettingsRobot
import com.crowleysimon.panel.testing.robots.SetupRobot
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
 * numbers in the robot are the production order rather than a guess.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class QuickSettingsRowsFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val panelRule = PanelActivityRobot()

    private val setup = SetupRobot(panelRule)
    private val quickSettings = QuickSettingsRobot(panelRule)

    @Inject
    lateinit var audio: AudioOps

    @Inject
    lateinit var torch: TorchOps

    @Inject
    lateinit var dnd: DndOps

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun theTorchRowTurnsTheLightOnAndOff() {
        val platform = torch as FakeTorchOps
        assertFalse(platform.on)
        quickSettings.openQuickSettingsAt(RowIds.FLASHLIGHT)

        quickSettings.activateSelectedRow()

        assertTrue("the row must reach the torch the graph bound", platform.on)
        // The row refreshes from the platform, so the page it is on is unchanged
        // and the row is still the focused one.
        quickSettings.assertRowDisplayed(RowIds.FLASHLIGHT)
        quickSettings.assertFirstFlashlightLabelDisplayed()

        quickSettings.activateSelectedRow()
        assertFalse(platform.on)
    }

    @Test
    fun aPhoneWithoutATorchSaysSoOnTheRow() {
        (torch as FakeTorchOps).avail = false
        quickSettings.resumePanel()
        quickSettings.openQuickSettingsAt(RowIds.FLASHLIGHT)

        quickSettings.assertTorchUnavailableDisplayedOnRow()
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
        setup.leaveSetup()
        quickSettings.openQuickSettings()

        // The four volume rows are consecutive, so the walk is one step each, and
        // the robot's selection assertion catches a mis-ordered page (the list-focus
        // wait it replaces only proved the list was live).
        var currentRow = RowIds.BRIGHTNESS
        for ((rowId, stream) in streams) {
            quickSettings.walkToRow(rowId, fromRowId = currentRow)
            currentRow = rowId
            val before = platform.volume(stream)
            quickSettings.increaseSelectedRow()
            assertEquals("$rowId must step up", before + 1, platform.volume(stream))
            quickSettings.decreaseSelectedRow()
            assertEquals("$rowId must step back", before, platform.volume(stream))
        }
    }

    @Test
    fun aVolumeStreamStopsAtItsCeilingInsteadOfGoingPastIt() {
        val platform = audio as FakeAudioOps
        val max = platform.maxes.getValue(VolumeStream.MEDIA)
        platform.vols[VolumeStream.MEDIA] = max
        quickSettings.openQuickSettingsAt(RowIds.VOLUME_MEDIA)

        quickSettings.increaseSelectedRow()

        assertEquals(max, platform.volume(VolumeStream.MEDIA))
    }

    @Test
    fun theProfileRowCyclesTheRingerModeAndWraps() {
        val platform = audio as FakeAudioOps
        assertEquals(RingerMode.RING, platform.ringerMode())
        quickSettings.openQuickSettingsAt(RowIds.PROFILE)

        quickSettings.increaseSelectedRow()
        assertEquals(RingerMode.VIBRATE, platform.ringerMode())
        quickSettings.decreaseSelectedRow()
        assertEquals(RingerMode.RING, platform.ringerMode())
        // Left from the first entry wraps round to the last.
        quickSettings.decreaseSelectedRow()
        assertEquals(RingerMode.SILENT, platform.ringerMode())
    }

    @Test
    fun withoutTheDndGrantTheRowOpensTheGrantInsteadOfPretending() {
        (dnd as FakeDndOps).access = false
        quickSettings.resumePanel()
        quickSettings.openQuickSettingsAt(RowIds.DND)

        quickSettings.assertDndAccessRequiredDisplayedOnRow()
        quickSettings.activateSelectedRow()

        assertEquals(
            Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS,
            quickSettings.nextAppStartedIntent()?.action,
        )
        assertFalse("nothing may be switched without the grant", (dnd as FakeDndOps).active)
    }

    @Test
    fun withTheDndGrantTheSameRowNowToggles() {
        quickSettings.openQuickSettingsAt(RowIds.DND)

        quickSettings.activateSelectedRow()

        assertTrue((dnd as FakeDndOps).active)
        quickSettings.activateSelectedRow()
        assertFalse((dnd as FakeDndOps).active)
    }
}
