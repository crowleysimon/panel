package com.crowleysimon.panel

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.ThemeMode
import com.crowleysimon.panel.testing.RecordingUiModeManagerShadow
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.pressHardwareKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
 * The pushed Settings screen's effects on the real activity: the theme applied
 * as the application night mode (D3), the Bluetooth/airplane/battery-saver jump
 * targets (D6/D7/D8), the missing-page toast with the own-jump cleared (D9),
 * OK/tap on a choice row (D11/D12), and a persisted LIGHT never being preceded
 * by the SYSTEM placeholder on relaunch, which relaunch-looped the panel (0006).
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(
    application = HiltTestApplication::class,
    sdk = [34],
    qualifiers = "w360dp-h800dp",
    shadows = [RecordingUiModeManagerShadow::class],
)
class SettingsEffectsFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @Inject
    lateinit var settingsStore: SettingsStore

    private val mainHandler = Handler(Looper.getMainLooper())

    /** How many times the modeled device relaunched the running activity. */
    private var relaunches = 0

    @Before
    fun setUp() {
        hiltRule.inject()
        RecordingUiModeManagerShadow.clear()
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context().getString(id)

    /** Leaves Setup, opens Settings and walks to [index] of the seven production rows. */
    private fun openSettingsAt(index: Int) {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        repeat(index) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.onNodeWithTag("row_${SETTINGS_ORDER[index]}").assertIsSelected()
    }

    private fun nextAppIntent(): Intent? {
        var started: Intent? = null
        composeRule.runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    @Test
    fun cyclingTheThemeAppliesTheApplicationNightMode() {
        openSettingsAt(0)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitNightMode(UiModeManager.MODE_NIGHT_NO)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitNightMode(UiModeManager.MODE_NIGHT_YES)

        // Over the edge and back to the stored SYSTEM entry. AUTO must arrive as this
        // real transition; the old pre-load placeholder write is gone, and with a
        // persisted LIGHT it used to relaunch-loop the panel (0006).
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitNightMode(UiModeManager.MODE_NIGHT_AUTO)
    }

    @Test
    fun theBluetoothRowStartsTheBluetoothSettingsPage() {
        openSettingsAt(3)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(
            android.provider.Settings.ACTION_BLUETOOTH_SETTINGS,
            nextAppIntent()?.action,
        )
    }

    @Test
    fun theAirplaneRowStartsTheAirplaneSettingsPage() {
        openSettingsAt(4)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(
            android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS,
            nextAppIntent()?.action,
        )
    }

    @Test
    fun theBatterySaverRowStartsTheBatterySaverSettingsPage() {
        openSettingsAt(5)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(
            android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS,
            nextAppIntent()?.action,
        )
    }

    @Test
    fun anUnavailableJumpTargetToastsAndClearsTheOwnJump() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .checkActivities(true)
        openSettingsAt(2)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(string(R.string.msg_no_settings_page), ShadowToast.getTextOfLatestToast())

        // The failed jump clears the own-jump flag, so a later interruption drops the
        // pushed screen like any other instead of stranding the user on it.
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        composeRule.onNodeWithText(THEME_ROW).assertDoesNotExist()
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
    }

    @Test
    fun okOnAChoiceRowDoesNothing() {
        openSettingsAt(0)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertNull("a choice row must not start an intent", nextAppIntent())
        // A no-op has no condition to wait for; a bounded settle is the only way to
        // give a wrong implementation time to land a write before the read (guidelines §13).
        Thread.sleep(200)
        assertEquals(
            "OK must not cycle the theme",
            ThemeMode.SYSTEM,
            runBlocking { settingsStore.themeMode.first() },
        )
    }

    @Test
    fun tappingAChoiceRowCyclesIt() {
        openSettingsAt(0)

        composeRule.onNodeWithTag("row_${RowIds.THEME}").performClick()

        awaitTheme(ThemeMode.LIGHT)
    }

    @Test
    fun aPersistedLightThemeNeverAppliesTheSystemDefaultOnRelaunch() {
        // Model the device from here: a changed application night mode is a
        // configuration change that relaunches the activity.
        installRelaunchModel()

        // Theme System -> Light through the real screen, the probe's exact path (0005/0006).
        openSettingsAt(0)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitTheme(ThemeMode.LIGHT)
        awaitNightMode(UiModeManager.MODE_NIGHT_NO)
        // Let the modeled relaunches the change caused drain.
        composeRule.waitForIdle()

        // Everything from the first NO onwards is the persisted-LIGHT regime. If AUTO
        // appears there, every creation bounces No -> Auto -> No and the panel
        // relaunch-loops until the app is force-stopped.
        val afterLight = RecordingUiModeManagerShadow.applied
            .dropWhile { it != UiModeManager.MODE_NIGHT_NO }
        assertFalse(
            "MODE_NIGHT_AUTO must never be applied once LIGHT is persisted, or every " +
                "creation relaunches the panel: applied=${RecordingUiModeManagerShadow.applied}, " +
                "relaunches=$relaunches",
            afterLight.contains(UiModeManager.MODE_NIGHT_AUTO),
        )
        assertEquals(
            "the persisted LIGHT theme must be the mode left behind",
            UiModeManager.MODE_NIGHT_NO,
            shadowOf(context().getSystemService(UiModeManager::class.java)).applicationNightMode,
        )
        assertTrue(
            "the panel must settle; the theme change relaunched it $relaunches times",
            relaunches <= 1,
        )
    }

    /**
     * A changed application night mode is a configuration change on a device,
     * which relaunches the activity. The model recreates it once per change and
     * stops at [RELAUNCH_MODEL_CAP], so a spinning panel fails the recreation
     * count instead of hanging the test.
     */
    private fun installRelaunchModel() {
        relaunches = 0
        RecordingUiModeManagerShadow.onApplicationNightModeChanged = {
            mainHandler.post { relaunchOnce() }
        }
    }

    private fun relaunchOnce() {
        if (relaunches >= RELAUNCH_MODEL_CAP) return
        composeRule.activityRule.scenario.onActivity { activity ->
            if (!activity.isDestroyed) {
                relaunches++
                activity.recreate()
            }
        }
    }

    /**
     * A bounded settle, because the theme state reaches `UiModeManager` through a
     * `LaunchedEffect` after the DataStore emission; the final assert carries the claim.
     */
    private fun awaitNightMode(expected: Int) {
        val uiMode = context().getSystemService(UiModeManager::class.java)
        val deadline = System.nanoTime() + STORE_TIMEOUT_NANOS
        while (System.nanoTime() < deadline && shadowOf(uiMode).applicationNightMode != expected) {
            composeRule.waitForIdle()
            Thread.sleep(10)
        }
        assertEquals(
            "the theme must be applied as the app's night mode",
            expected,
            shadowOf(uiMode).applicationNightMode,
        )
    }

    /**
     * The write lands on the DataStore's own scope, so the read has to leave room
     * for it — and it must not sit inside `waitUntil`, whose loop starves the very
     * write it is polling for.
     */
    private fun awaitTheme(expected: ThemeMode) {
        val deadline = System.nanoTime() + STORE_TIMEOUT_NANOS
        var seen: ThemeMode? = null
        while (System.nanoTime() < deadline) {
            seen = runBlocking { settingsStore.themeMode.first() }
            if (seen == expected) return
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals("the theme must reach the real DataStore", expected, seen)
    }

    private companion object {
        const val THEME_ROW = "1 Theme"
        const val STORE_TIMEOUT_NANOS = 10_000_000_000L
        const val RELAUNCH_MODEL_CAP = 8

        val SETTINGS_ORDER = listOf(
            RowIds.THEME,
            RowIds.HINT_STYLE,
            RowIds.JUMP_WIFI,
            RowIds.JUMP_BLUETOOTH,
            RowIds.JUMP_AIRPLANE,
            RowIds.JUMP_BATTERY,
            RowIds.PANEL_SETUP,
        )
    }
}
