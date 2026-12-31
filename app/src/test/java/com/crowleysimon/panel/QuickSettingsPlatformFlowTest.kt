package com.crowleysimon.panel

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Looper
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.di.TestOpsBinding
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsController
import com.crowleysimon.panel.settings.ToggleRow
import com.crowleysimon.panel.settings.brightnessToSetting
import com.crowleysimon.panel.settings.settingToBrightnessPercent
import com.crowleysimon.panel.testing.nextStartedIntent
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.QuickSettingsRobot
import com.crowleysimon.panel.testing.robots.SetupRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/**
 * The quick-settings rows through the **production** platform ops, not the
 * `TestOpsModule` fakes.
 *
 * The pass's central finding was that every row write here was asserted on a
 * `FakeSystemSettingsOps`/`FakeAudioOps`/`FakeTorchOps`/`FakeDndOps` field — the
 * very binding whose platform behaviour the rows claim. `TestOpsBinding.useProduction`
 * swaps those fakes for `AndroidSystemSettingsOps`, `AndroidAudioOps`,
 * `AndroidTorchOps` and `AndroidDndOps`, and the assertions read the Robolectric
 * platform shadows: `Settings.System.getInt(SCREEN_BRIGHTNESS / ACCELEROMETER_ROTATION)`,
 * `AudioManager.getRingerMode()/getStreamVolume()`, `Shadows.shadowOf(cameraManager).getTorchMode()`
 * and `NotificationManager.getCurrentInterruptionFilter()`.
 *
 * It also carries the rows about the page's live state — the exact nine
 * numbered rows (C1/F6), slider drag and thumb resync (C14/C15), system
 * broadcasts and the brightness observer (C17), the camera torch callback
 * (C18), OK/tap on sliders and choices (C20/C21) and held Left/Right stepping
 * (R6) — because those are only honestly observable with the production ops
 * bound.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class QuickSettingsPlatformFlowTest {

    // Dagger resolves the ops binding when the compose rule launches the activity,
    // which is before `@Before`.
    init {
        TestOpsBinding.useProduction = true
    }

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val panelRule = PanelActivityRobot()

    private val setup = SetupRobot(panelRule)
    private val quickSettings = QuickSettingsRobot(panelRule)

    @Inject
    lateinit var settingsController: SettingsController

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun resetOps() {
        TestOpsBinding.useProduction = false
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int, vararg args: Any): String =
        if (args.isEmpty()) context().getString(id) else context().getString(id, *args)

    private fun androidAudio(): AudioManager = context().getSystemService(AudioManager::class.java)

    private fun notificationManager(): NotificationManager =
        context().getSystemService(NotificationManager::class.java)

    private fun cameraManager(): CameraManager =
        context().getSystemService(CameraManager::class.java)

    private fun settingInt(name: String, default: Int = -1): Int =
        Settings.System.getInt(context().contentResolver, name, default)

    /** `Settings.System.canWrite` is gated by the WRITE_SETTINGS app op (API 34). */
    private fun setWriteSettings(allowed: Boolean) {
        shadowOf(context().getSystemService(AppOpsManager::class.java)).setMode(
            AppOpsManager.OPSTR_WRITE_SETTINGS,
            android.os.Process.myUid(),
            context().packageName,
            if (allowed) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_IGNORED,
        )
    }

    /**
     * Replays the production percent loop: the slider's displayed value is the
     * setting mapped back, and each key step targets that value + 10, so the
     * read-back rounds through [brightnessToSetting]/[settingToBrightnessPercent].
     * Returns the raw setting and the percent the row will display for it.
     */
    private fun expectedBrightnessAfter(vararg deltas: Int): Pair<Int, Int> {
        var percent = settingToBrightnessPercent(128)
        var raw = 128
        deltas.forEach { delta ->
            raw = brightnessToSetting((percent + delta).coerceIn(0, 100))
            percent = settingToBrightnessPercent(raw)
        }
        return raw to percent
    }

    // --- Platform writes -------------------------------------------------------------------------

    @Test
    fun brightnessStepsTheRealSystemSetting() {
        setWriteSettings(allowed = true)
        quickSettings.openQuickSettingsAt(RowIds.BRIGHTNESS)
        quickSettings.assertBrightnessPercentageDisplayed(50)

        quickSettings.increaseSelectedRow()

        val (raw, displayed) = expectedBrightnessAfter(10)
        assertEquals(
            "the step must reach Settings.System.SCREEN_BRIGHTNESS",
            raw,
            settingInt(Settings.System.SCREEN_BRIGHTNESS),
        )
        quickSettings.assertBrightnessPercentageDisplayed(displayed)
        quickSettings.assertBrightnessPercentageAbsent(50)

        quickSettings.decreaseSelectedRow()
        val (backRaw, backDisplayed) = expectedBrightnessAfter(10, -10)
        assertEquals(backRaw, settingInt(Settings.System.SCREEN_BRIGHTNESS))
        quickSettings.assertBrightnessPercentageDisplayed(backDisplayed)
    }

    @Test
    fun refusedBrightnessOpensTheRealWriteSettingsGrantAndDoesNotWrite() {
        setWriteSettings(allowed = false)
        quickSettings.openQuickSettingsAt(RowIds.BRIGHTNESS)

        quickSettings.increaseSelectedRow()

        val grant = panelRule.activity.nextStartedIntent()
        assertEquals(Settings.ACTION_MANAGE_WRITE_SETTINGS, grant?.action)
        assertEquals("package:${context().packageName}", grant?.data?.toString())
        assertEquals(
            "a refused brightness row must not write",
            -1,
            settingInt(Settings.System.SCREEN_BRIGHTNESS),
        )
        quickSettings.assertBrightnessPercentageDisplayed(50)
    }

    @Test
    fun autoRotateTogglesTheRealSystemSetting() {
        setWriteSettings(allowed = true)
        quickSettings.openQuickSettingsAt(RowIds.ROTATE)

        quickSettings.activateSelectedRow()

        assertEquals(
            "the toggle must reach Settings.System.ACCELEROMETER_ROTATION",
            0,
            settingInt(Settings.System.ACCELEROMETER_ROTATION),
        )

        quickSettings.activateSelectedRow()
        assertEquals(1, settingInt(Settings.System.ACCELEROMETER_ROTATION))
    }

    @Test
    fun profileCyclesTheRealRingerMode() {
        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(true)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, androidAudio().ringerMode)
        quickSettings.openQuickSettingsAt(RowIds.PROFILE)

        quickSettings.increaseSelectedRow()
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, androidAudio().ringerMode)

        quickSettings.increaseSelectedRow()
        assertEquals(AudioManager.RINGER_MODE_SILENT, androidAudio().ringerMode)

        quickSettings.increaseSelectedRow()
        assertEquals("the cycle wraps", AudioManager.RINGER_MODE_NORMAL, androidAudio().ringerMode)
    }

    @Test
    fun eachVolumeRowStepsItsOwnRealStream() {
        val audio = androidAudio()
        // One mid-range value per stream, then the production refresh trigger reads them back.
        val streams = listOf(
            RowIds.VOLUME_MEDIA to AudioManager.STREAM_MUSIC,
            RowIds.VOLUME_CALL to AudioManager.STREAM_VOICE_CALL,
            RowIds.VOLUME_NOTIFICATION to AudioManager.STREAM_NOTIFICATION,
            RowIds.VOLUME_ALARM to AudioManager.STREAM_ALARM,
        )
        streams.forEach { (_, stream) -> audio.setStreamVolume(stream, 2, 0) }
        setup.leaveSetup()
        quickSettings.resumePanel()

        quickSettings.openQuickSettings()

        var currentRow = RowIds.BRIGHTNESS
        for ((rowId, stream) in streams) {
            quickSettings.walkToRow(rowId, fromRowId = currentRow)
            currentRow = rowId
            val before = audio.getStreamVolume(stream)
            quickSettings.increaseSelectedRow()
            assertEquals("$rowId must step up its own stream", before + 1, audio.getStreamVolume(stream))
            streams.filter { it.second != stream }.forEach { (other, otherStream) ->
                assertEquals(
                    "stepping $rowId must not touch $other",
                    2,
                    audio.getStreamVolume(otherStream),
                )
            }
            quickSettings.decreaseSelectedRow()
            assertEquals(before, audio.getStreamVolume(stream))
        }
    }

    @Test
    fun dndRowEnablesWhenPolicyAccessIsGranted() {
        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(false)
        setup.leaveSetup()
        quickSettings.resumePanel()
        assertFalse(
            "without policy access the DND row must be disabled",
            dndRow().enabled,
        )

        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(true)
        quickSettings.resumePanel()

        val row = dndRow()
        assertTrue("granting policy access must enable the DND row", row.enabled)
        assertNull("granted access must clear the disabled reason", row.disabledReason)
    }

    @Test
    fun dndTogglesTheRealInterruptionFilter() {
        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(true)
        setup.leaveSetup()
        quickSettings.resumePanel()

        quickSettings.openQuickSettings()
        quickSettings.walkToRow(RowIds.DND)

        quickSettings.activateSelectedRow()

        assertEquals(
            "the toggle must reach NotificationManager.setInterruptionFilter",
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            notificationManager().currentInterruptionFilter,
        )

        quickSettings.activateSelectedRow()
        assertEquals(
            NotificationManager.INTERRUPTION_FILTER_ALL,
            notificationManager().currentInterruptionFilter,
        )
    }

    @Test
    fun dndDigitActsOnTheRealInterruptionFilter() {
        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(true)
        setup.leaveSetup()
        quickSettings.resumePanel()
        quickSettings.openQuickSettings()

        // "5" is the Do Not Disturb row: the digit selects and activates it in one dispatch.
        quickSettings.pressNumberShortcut(5)

        quickSettings.assertRowSelected(RowIds.DND)
        assertEquals(
            "the digit must reach the real DND binding",
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            notificationManager().currentInterruptionFilter,
        )
    }

    // --- Torch, through the real CameraManager shadow ---------------------------------------------

    private fun addCamera() {
        // Robolectric's fake characteristics do not declare flash capability.
        // AndroidTorchOps must therefore keep the flashlight unavailable; its
        // capability and callback selection is exercised by FlashCapableCameraSelectionTest.
        shadowOf(cameraManager()).addCamera(
            "0",
            org.robolectric.util.ReflectionHelpers.callConstructor(CameraCharacteristics::class.java),
        )
    }

    @Test
    fun fakeCameraWithoutFlashNeverActivatesTorch() {
        setup.leaveSetup()
        addCamera()
        quickSettings.resumePanel()
        quickSettings.openQuickSettingsAt(RowIds.FLASHLIGHT)
        quickSettings.assertTorchUnavailableDisplayed()

        // A callback cannot create a flash capability absent from camera characteristics.
        cameraManager().setTorchMode("0", false)
        quickSettings.awaitQuickSettingsRefresh()
        quickSettings.assertFlashlightLabelDisplayed()
        quickSettings.activateSelectedRow()
        assertFalse(shadowOf(cameraManager()).getTorchMode("0"))
    }

    @Test
    fun unavailableTorchToastsAndStaysOff() {
        quickSettings.openQuickSettingsAt(RowIds.FLASHLIGHT)
        quickSettings.assertTorchUnavailableDisplayed()

        quickSettings.activateSelectedRow()

        assertEquals(
            string(R.string.reason_torch_unavailable),
            ShadowToast.getTextOfLatestToast(),
        )
        quickSettings.assertFlashlightLabelDisplayed()
    }

    // --- Exact nine rows, sliders, taps and holds -------------------------------------------------

    @Test
    fun thereAreExactlyNineNumberedRowsAndTwoSectionHeaders() {
        setup.leaveSetup()
        quickSettings.openQuickSettings()
        quickSettings.assertExactlyNineNumberedRowsAndTwoSectionHeaders()
    }

    @Test
    fun draggingTheBrightnessSliderStepsThroughTheRealWrite() {
        setWriteSettings(allowed = true)
        quickSettings.openQuickSettingsAt(RowIds.BRIGHTNESS)

        quickSettings.dragBrightnessSliderOneStep()

        val (raw, displayed) = expectedBrightnessAfter(10)
        assertEquals(
            "a drag past half a step must step the slider once",
            raw,
            settingInt(Settings.System.SCREEN_BRIGHTNESS),
        )
        quickSettings.assertBrightnessPercentageDisplayed(displayed)
    }

    @Test
    fun externalBrightnessChangeResyncsTheSliderThumb() {
        quickSettings.openQuickSettingsAt(RowIds.BRIGHTNESS)
        quickSettings.assertBrightnessSliderValue(50f)

        // The production ContentObserver on SCREEN_BRIGHTNESS is the refresh trigger.
        val raw = brightnessToSetting(80)
        Settings.System.putInt(
            context().contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            raw,
        )
        shadowOf(Looper.getMainLooper()).idle()
        quickSettings.awaitQuickSettingsRefresh()

        val displayed = settingToBrightnessPercent(raw)
        quickSettings.assertBrightnessPercentageDisplayed(displayed)
        quickSettings.assertBrightnessSliderValue(displayed.toFloat())
    }

    @Test
    fun volumeBroadcastRefreshesTheRows() {
        val audio = androidAudio()
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 3, 0)
        setup.leaveSetup()
        quickSettings.resumePanel()
        quickSettings.openQuickSettings()
        quickSettings.walkToRow(RowIds.VOLUME_MEDIA)
        quickSettings.assertVolumeLevelDisplayed(3, max)

        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 6, 0)
        context().sendBroadcast(Intent(VOLUME_CHANGED_ACTION))
        shadowOf(Looper.getMainLooper()).idle()
        quickSettings.awaitQuickSettingsRefresh()

        quickSettings.assertVolumeLevelDisplayed(6, max)
        quickSettings.assertVolumeLevelAbsent(3, max)
    }

    @Test
    fun interruptionFilterBroadcastRefreshesTheDndRow() {
        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(true)
        quickSettings.openQuickSettingsAt(RowIds.DND)
        assertFalse("the row must start off", dndRowChecked())

        notificationManager().setInterruptionFilter(
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
        )
        context().sendBroadcast(Intent(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        quickSettings.awaitQuickSettingsRefresh()

        // The production receiver rebuilt the rows from the platform filter. The row's
        // checked state is read from the controller the activity renders, since a
        // Material Switch with `onCheckedChange = null` carries no toggleable semantics.
        assertTrue("the broadcast must refresh the rows", dndRowChecked())
    }

    private fun dndRow(): ToggleRow =
        settingsController.sections.value.flatMap { it.rows }
            .first { it.id == RowIds.DND } as ToggleRow

    private fun dndRowChecked(): Boolean = dndRow().checked

    @Test
    fun centerOnASliderOrChoiceRowDoesNothing() {
        quickSettings.openQuickSettingsAt(RowIds.BRIGHTNESS)
        val brightnessBefore = settingInt(Settings.System.SCREEN_BRIGHTNESS)
        val ringerBefore = androidAudio().ringerMode

        quickSettings.activateSelectedRow()

        assertEquals(
            "OK on a slider must not adjust it",
            brightnessBefore,
            settingInt(Settings.System.SCREEN_BRIGHTNESS),
        )

        quickSettings.walkToRow(RowIds.PROFILE)
        quickSettings.activateSelectedRow()

        assertEquals("OK on a choice row must not cycle it", ringerBefore, androidAudio().ringerMode)
        assertNull("neither row may start an intent", panelRule.activity.nextStartedIntent())
    }

    @Test
    fun tappingAToggleOrChoiceRowActsThroughTheRealWrite() {
        setWriteSettings(allowed = true)
        quickSettings.openQuickSettingsAt(RowIds.ROTATE)

        quickSettings.tapRow(RowIds.ROTATE)
        assertEquals(0, settingInt(Settings.System.ACCELEROMETER_ROTATION))

        quickSettings.tapRow(RowIds.PROFILE)
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, androidAudio().ringerMode)
    }

    @Test
    fun aHeldRightStepsTheSliderOnEveryRepeat() {
        setWriteSettings(allowed = true)
        quickSettings.openQuickSettingsAt(RowIds.BRIGHTNESS)

        // Initial press plus three auto-repeats, one main-loop message each.
        quickSettings.holdIncrease(repeats = 3)

        val (raw, displayed) = expectedBrightnessAfter(10, 10, 10, 10)
        assertEquals(
            "every repeat must step the slider",
            raw,
            settingInt(Settings.System.SCREEN_BRIGHTNESS),
        )
        quickSettings.assertBrightnessPercentageDisplayed(displayed)
    }

    private companion object {
        const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
    }
}
