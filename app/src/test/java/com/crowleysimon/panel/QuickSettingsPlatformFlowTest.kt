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
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.up
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.di.TestOpsBinding
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsController
import com.crowleysimon.panel.settings.ToggleRow
import com.crowleysimon.panel.settings.brightnessToSetting
import com.crowleysimon.panel.settings.settingToBrightnessPercent
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.holdHardwareKey
import com.crowleysimon.panel.testing.nextStartedIntent
import com.crowleysimon.panel.testing.pressHardwareKey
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
    val composeRule = createAndroidComposeRule<PanelActivity>()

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
        composeRule.onNodeWithTag("row_$rowId").assertIsSelected()
    }

    /**
     * A pause/resume, which is what re-reads the rows (`onStart` -> `SettingsController.refresh`).
     * Needed whenever a shadow is armed after the activity started but before the flip.
     */
    private fun resumePanel() {
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    // --- Platform writes -------------------------------------------------------------------------

    @Test
    fun brightnessStepsTheRealSystemSetting() {
        setWriteSettings(allowed = true)
        openQuickSettingsAt(RowIds.BRIGHTNESS)
        composeRule.onNodeWithText("50%").assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)

        val (raw, displayed) = expectedBrightnessAfter(10)
        assertEquals(
            "the step must reach Settings.System.SCREEN_BRIGHTNESS",
            raw,
            settingInt(Settings.System.SCREEN_BRIGHTNESS),
        )
        composeRule.onNodeWithText("$displayed%").assertIsDisplayed()
        composeRule.onNodeWithText("50%").assertDoesNotExist()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        val (backRaw, backDisplayed) = expectedBrightnessAfter(10, -10)
        assertEquals(backRaw, settingInt(Settings.System.SCREEN_BRIGHTNESS))
        composeRule.onNodeWithText("$backDisplayed%").assertIsDisplayed()
    }

    @Test
    fun refusedBrightnessOpensTheRealWriteSettingsGrantAndDoesNotWrite() {
        setWriteSettings(allowed = false)
        openQuickSettingsAt(RowIds.BRIGHTNESS)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)

        val grant = composeRule.activity.nextStartedIntent()
        assertEquals(Settings.ACTION_MANAGE_WRITE_SETTINGS, grant?.action)
        assertEquals("package:${context().packageName}", grant?.data?.toString())
        assertEquals(
            "a refused brightness row must not write",
            -1,
            settingInt(Settings.System.SCREEN_BRIGHTNESS),
        )
        composeRule.onNodeWithText("50%").assertIsDisplayed()
    }

    @Test
    fun autoRotateTogglesTheRealSystemSetting() {
        setWriteSettings(allowed = true)
        openQuickSettingsAt(RowIds.ROTATE)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(
            "the toggle must reach Settings.System.ACCELEROMETER_ROTATION",
            0,
            settingInt(Settings.System.ACCELEROMETER_ROTATION),
        )

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(1, settingInt(Settings.System.ACCELEROMETER_ROTATION))
    }

    @Test
    fun profileCyclesTheRealRingerMode() {
        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(true)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, androidAudio().ringerMode)
        openQuickSettingsAt(RowIds.PROFILE)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, androidAudio().ringerMode)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(AudioManager.RINGER_MODE_SILENT, androidAudio().ringerMode)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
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
        leaveSetup()
        resumePanel()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")

        var walked = 0
        for ((rowId, stream) in streams) {
            repeat(ORDER.indexOf(rowId) - walked) {
                composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
            }
            walked = ORDER.indexOf(rowId)
            composeRule.onNodeWithTag("row_$rowId").assertIsSelected()
            val before = audio.getStreamVolume(stream)
            composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertEquals("$rowId must step up its own stream", before + 1, audio.getStreamVolume(stream))
            streams.filter { it.second != stream }.forEach { (other, otherStream) ->
                assertEquals(
                    "stepping $rowId must not touch $other",
                    2,
                    audio.getStreamVolume(otherStream),
                )
            }
            composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
            assertEquals(before, audio.getStreamVolume(stream))
        }
    }

    @Test
    fun dndRowEnablesWhenPolicyAccessIsGranted() {
        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(false)
        leaveSetup()
        resumePanel()
        assertFalse(
            "without policy access the DND row must be disabled",
            dndRow().enabled,
        )

        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(true)
        resumePanel()

        val row = dndRow()
        assertTrue("granting policy access must enable the DND row", row.enabled)
        assertNull("granted access must clear the disabled reason", row.disabledReason)
    }

    @Test
    fun dndTogglesTheRealInterruptionFilter() {
        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(true)
        leaveSetup()
        resumePanel()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")
        repeat(ORDER.indexOf(RowIds.DND)) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.onNodeWithTag("row_${RowIds.DND}").assertIsSelected()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(
            "the toggle must reach NotificationManager.setInterruptionFilter",
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            notificationManager().currentInterruptionFilter,
        )

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(
            NotificationManager.INTERRUPTION_FILTER_ALL,
            notificationManager().currentInterruptionFilter,
        )
    }

    @Test
    fun dndDigitActsOnTheRealInterruptionFilter() {
        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(true)
        leaveSetup()
        resumePanel()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")

        // "5" is the Do Not Disturb row: the digit selects and activates it in one dispatch.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_5)

        composeRule.onNodeWithTag("row_${RowIds.DND}").assertIsSelected()
        assertEquals(
            "the digit must reach the real DND binding",
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            notificationManager().currentInterruptionFilter,
        )
    }

    // --- Torch, through the real CameraManager shadow ---------------------------------------------

    private fun addCamera() {
        // The SDK constructor is package-private; the instrumented android-all jar Robolectric
        // loads exposes a no-arg one, reached the same way Robolectric's own tests reach it.
        shadowOf(cameraManager()).addCamera(
            "0",
            org.robolectric.util.ReflectionHelpers.callConstructor(CameraCharacteristics::class.java),
        )
    }

    @Test
    fun cameraTorchCallbackFlipsAvailabilityAndRefreshesTheRow() {
        leaveSetup()
        addCamera()
        // A stop/start re-runs `AndroidTorchOps.startObserving`, which reads the camera list.
        resumePanel()
        openQuickSettingsAt(RowIds.FLASHLIGHT)
        composeRule.onNodeWithText(string(R.string.reason_torch_unavailable)).assertIsDisplayed()

        // What the platform delivers to a registered torch callback; Robolectric only
        // models it through setTorchMode, which is exactly the callback path.
        cameraManager().setTorchMode("0", false)
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.reason_torch_unavailable)).assertDoesNotExist()
        composeRule.onNodeWithText("3 Flashlight").assertIsDisplayed()
    }

    @Test
    fun torchRowTogglesTheRealCameraTorch() {
        leaveSetup()
        addCamera()
        resumePanel()
        // Make the row available so its enabled state is the production one.
        cameraManager().setTorchMode("0", false)
        openQuickSettingsAt(RowIds.FLASHLIGHT)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertTrue(
            "the row must reach CameraManager.setTorchMode",
            shadowOf(cameraManager()).getTorchMode("0"),
        )
        composeRule.onNodeWithTag("row_${RowIds.FLASHLIGHT}").assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertFalse(shadowOf(cameraManager()).getTorchMode("0"))
    }

    @Test
    fun unavailableTorchToastsAndStaysOff() {
        openQuickSettingsAt(RowIds.FLASHLIGHT)
        composeRule.onNodeWithText(string(R.string.reason_torch_unavailable)).assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(
            string(R.string.reason_torch_unavailable),
            ShadowToast.getTextOfLatestToast(),
        )
        composeRule.onNodeWithText("3 Flashlight").assertIsDisplayed()
    }

    // --- Exact nine rows, sliders, taps and holds -------------------------------------------------

    @Test
    fun thereAreExactlyNineNumberedRowsAndTwoSectionHeaders() {
        leaveSetup()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")
        // The first of the two section headers leads the first row (sentence case in v2).
        composeRule.onNodeWithText(string(R.string.section_display)).assertIsDisplayed()

        // Walking all nine: each row is selected and scrolled into view as it is reached,
        // and its numbered label renders. A tenth row would be the tenth step.
        ORDER.forEachIndexed { index, rowId ->
            composeRule.onNodeWithTag("row_$rowId").assertIsSelected()
            composeRule.onNodeWithText(NUMBERED_LABELS[index]).assertIsDisplayed()
            if (rowId == RowIds.PROFILE) {
                // The sound section header leads the profile row (sentence case in v2).
                composeRule.onNodeWithText(string(R.string.section_sound))
                    .assertIsDisplayed()
            }
            if (index < ORDER.lastIndex) {
                composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
            }
        }

        // A tenth row would take the next Down; the production cap means the list wraps
        // straight back to the first row instead.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("row_${RowIds.BRIGHTNESS}").assertIsSelected()

        // "0" is not a numbered shortcut, so it must not select anything either.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_0)
        composeRule.onNodeWithTag("row_${RowIds.BRIGHTNESS}").assertIsSelected()
    }

    @Test
    fun draggingTheBrightnessSliderStepsThroughTheRealWrite() {
        setWriteSettings(allowed = true)
        openQuickSettingsAt(RowIds.BRIGHTNESS)

        composeRule.onNodeWithTag("slider_${RowIds.BRIGHTNESS}").performTouchInput {
            down(center)
            moveTo(center + Offset(width * 0.12f, 0f))
            up()
        }

        val (raw, displayed) = expectedBrightnessAfter(10)
        assertEquals(
            "a drag past half a step must step the slider once",
            raw,
            settingInt(Settings.System.SCREEN_BRIGHTNESS),
        )
        composeRule.onNodeWithText("$displayed%").assertIsDisplayed()
    }

    @Test
    fun externalBrightnessChangeResyncsTheSliderThumb() {
        openQuickSettingsAt(RowIds.BRIGHTNESS)
        composeRule.onNodeWithTag("slider_${RowIds.BRIGHTNESS}")
            .assertRangeInfoEquals(ProgressBarRangeInfo(0.5f, 0f..1f))

        // The production ContentObserver on SCREEN_BRIGHTNESS is the refresh trigger.
        val raw = brightnessToSetting(80)
        Settings.System.putInt(
            context().contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            raw,
        )
        shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()

        val displayed = settingToBrightnessPercent(raw)
        composeRule.onNodeWithText("$displayed%").assertIsDisplayed()
        composeRule.onNodeWithTag("slider_${RowIds.BRIGHTNESS}")
            .assertRangeInfoEquals(ProgressBarRangeInfo(displayed / 100f, 0f..1f))
    }

    @Test
    fun volumeBroadcastRefreshesTheRows() {
        val audio = androidAudio()
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 3, 0)
        leaveSetup()
        resumePanel()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")
        repeat(ORDER.indexOf(RowIds.VOLUME_MEDIA)) {
            composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        }
        composeRule.onNodeWithText("3/$max").assertIsDisplayed()

        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 6, 0)
        context().sendBroadcast(Intent(VOLUME_CHANGED_ACTION))
        shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("6/$max").assertIsDisplayed()
        composeRule.onNodeWithText("3/$max").assertDoesNotExist()
    }

    @Test
    fun interruptionFilterBroadcastRefreshesTheDndRow() {
        shadowOf(notificationManager()).setNotificationPolicyAccessGranted(true)
        openQuickSettingsAt(RowIds.DND)
        assertFalse("the row must start off", dndRowChecked())

        notificationManager().setInterruptionFilter(
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
        )
        context().sendBroadcast(Intent(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()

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
        openQuickSettingsAt(RowIds.BRIGHTNESS)
        val brightnessBefore = settingInt(Settings.System.SCREEN_BRIGHTNESS)
        val ringerBefore = androidAudio().ringerMode

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(
            "OK on a slider must not adjust it",
            brightnessBefore,
            settingInt(Settings.System.SCREEN_BRIGHTNESS),
        )

        repeat(ORDER.indexOf(RowIds.PROFILE)) {
            composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        }
        composeRule.onNodeWithTag("row_${RowIds.PROFILE}").assertIsSelected()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals("OK on a choice row must not cycle it", ringerBefore, androidAudio().ringerMode)
        assertNull("neither row may start an intent", composeRule.activity.nextStartedIntent())
    }

    @Test
    fun tappingAToggleOrChoiceRowActsThroughTheRealWrite() {
        setWriteSettings(allowed = true)
        openQuickSettingsAt(RowIds.ROTATE)

        composeRule.onNodeWithTag("row_${RowIds.ROTATE}").performClick()
        assertEquals(0, settingInt(Settings.System.ACCELEROMETER_ROTATION))

        composeRule.onNodeWithTag("row_${RowIds.PROFILE}").performClick()
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, androidAudio().ringerMode)
    }

    @Test
    fun aHeldRightStepsTheSliderOnEveryRepeat() {
        setWriteSettings(allowed = true)
        openQuickSettingsAt(RowIds.BRIGHTNESS)

        // Initial press plus three auto-repeats, one main-loop message each.
        composeRule.holdHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT, repeats = 3)

        val (raw, displayed) = expectedBrightnessAfter(10, 10, 10, 10)
        assertEquals(
            "every repeat must step the slider",
            raw,
            settingInt(Settings.System.SCREEN_BRIGHTNESS),
        )
        composeRule.onNodeWithText("$displayed%").assertIsDisplayed()
    }

    private companion object {
        const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"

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

        /** The nine numbered labels the page must render, in production order. */
        val NUMBERED_LABELS = listOf(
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
