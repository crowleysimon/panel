package com.crowleysimon.panel

import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.crowleysimon.panel.di.TestAppModule
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.testing.dispatchKey
import com.crowleysimon.panel.testing.nextAppStartedIntent
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.text.SimpleDateFormat
import java.time.Clock
import java.time.Duration
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class PanelActivityFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @Inject
    lateinit var clock: Clock

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun resetLearning() {
        KeyLearningState.startLearning()
        KeyLearningState.stopLearning()
    }

    @Test
    fun launcherEntryShowsTheSetupPageOnTheRealGraph() {
        // "Panel setup" renders twice by design: top-bar title + page headline.
        composeRule.onAllNodesWithText("Panel setup").onFirst().assertIsDisplayed()
    }

    @Test
    fun callKeyPopsToRootAndFlipsToQuickSettings() {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_CALL) }
        composeRule.onAllNodesWithText("Quick settings").onFirst().assertIsDisplayed()
    }

    @Test
    fun poundKeyPushesTheSettingsScreen() {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_POUND) }
        // "Settings" alone is ambiguous (the Setup hint bar renders that label too):
        // assert Settings-only content, and that the pushed Setup screen is gone.
        composeRule.onAllNodesWithText("1 Theme").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("5 Panel button").assertDoesNotExist()
    }

    @Test
    fun settingsJumpRowStartsTheSystemSettingsIntent() {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_POUND) }
        var started: android.content.Intent? = null
        composeRule.onAllNodesWithText("Wi-Fi", substring = true).onFirst().performClick()
        composeRule.runOnUiThread { started = nextAppStartedIntent() }
        assertNotNull(started)
        assertEquals(android.provider.Settings.ACTION_WIFI_SETTINGS, started?.action)
    }

    @Test
    fun backKeyClosesLauncherSetupBackToNotifications() {
        // Re-homes wave-1's machine test `setup opened from launcher closes on back`.
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_BACK) }
        composeRule.onAllNodesWithText("Notifications").onFirst().assertIsDisplayed()
    }

    @Test
    fun fullNavigationRoundTripSetupToNotificationsToQuickSettingsToSettingsAndBack() {
        // Close launcher-opened Setup -> Notifications.
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_BACK) }
        composeRule.onAllNodesWithText("Notifications").onFirst().assertIsDisplayed()

        // Call flips Notifications -> Quick settings.
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_CALL) }
        composeRule.onAllNodesWithText("Quick settings").onFirst().assertIsDisplayed()

        // Pound opens Settings, Back returns to Quick settings.
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_POUND) }
        composeRule.onAllNodesWithText("1 Theme").onFirst().assertIsDisplayed()
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_BACK) }
        composeRule.onAllNodesWithText("Quick settings").onFirst().assertIsDisplayed()
    }

    @Test
    fun learningGateSuppressesGlobalKeys() {
        KeyLearningState.startLearning()
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_CALL) }
        // Still on Setup: the gate swallowed Call instead of flipping underneath.
        composeRule.onAllNodesWithText("Panel setup").onFirst().assertIsDisplayed()
    }

    @Test
    fun interruptionDropsPushedSetupBackToNotifications() {
        // Wave-1 `interruption inside setup resets and drops the return page`,
        // re-homed onto the real navigator: a non-own-jump pause pops to root.
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        composeRule.onNodeWithText("Panel setup").assertDoesNotExist()
        composeRule.onAllNodesWithText("Notifications").onFirst().assertIsDisplayed()
    }

    @Test
    fun setupHashHintPushesTheSettingsScreen() {
composeRule.onNodeWithText("#").performClick()
        composeRule.onAllNodesWithText("1 Theme").onFirst().assertIsDisplayed()
    }

    @Test
    fun secondPoundKeyPopsBackToTheRoot() {
        // The Settings hint bar's `# Close` calls this exact handleKey(Pound) path;
        // JVM-side, a post-retarget wrapper's hint bar never gets laid out (see
        // ledger), so the toggle is pinned through the hardware input and the hint's
        // logic through AppControllerTest + the Setup-hint E2E above.
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_POUND) }
        composeRule.onAllNodesWithText("1 Theme").onFirst().assertIsDisplayed()
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_POUND) }
        composeRule.onAllNodesWithText("Notifications").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("5 Panel button").assertDoesNotExist()
    }

    @Test
    fun theHeaderClockTicksEveryThirtySeconds() {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(KeyEvent.KEYCODE_BACK) }
        val first = clock.millis()
        val firstLabel = "  " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(first))
        composeRule.onAllNodesWithText(firstLabel, substring = true).onFirst().assertIsDisplayed()

        // The application clock moves, then the view model's 30 s tick fires.
        TestAppModule.clock.advanceByMillis(60_000)
        composeRule.runOnUiThread {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30))
        }
        composeRule.waitForIdle()

        val secondLabel = "  " +
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(first + 60_000))
        composeRule.onAllNodesWithText(secondLabel, substring = true).onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText(firstLabel, substring = true).assertCountEquals(0)
    }
}
