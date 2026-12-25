package com.crowleysimon.panel

import com.crowleysimon.panel.di.TestAppModule
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.activity.PanelActivityFlowRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.text.SimpleDateFormat
import java.time.Clock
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
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class PanelActivityFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = PanelActivityRobot()

    private val panel = PanelActivityFlowRobot(composeRule)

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
        panel.assertFirstTextDisplayed("Panel setup")
    }

    @Test
    fun callKeyPopsToRootAndFlipsToQuickSettings() {
        panel.dispatchCall()
        panel.assertFirstTextDisplayed("Quick settings")
    }

    @Test
    fun poundKeyPushesTheSettingsScreen() {
        panel.dispatchPound()
        // "Settings" alone is ambiguous (the Setup hint bar renders that label too):
        // assert Settings-only content, and that the pushed Setup screen is gone.
        panel.assertFirstTextDisplayed("1 Theme")
        panel.assertTextAbsent("5 Panel button")
    }

    @Test
    fun settingsJumpRowStartsTheSystemSettingsIntent() {
        panel.dispatchPound()
        panel.clickFirstWifiRow()
        val started = panel.readStartedAppIntent()
        assertNotNull(started)
        assertEquals(android.provider.Settings.ACTION_WIFI_SETTINGS, started?.action)
    }

    @Test
    fun backKeyClosesLauncherSetupBackToNotifications() {
        // Re-homes wave-1's machine test `setup opened from launcher closes on back`.
        panel.dispatchBack()
        panel.assertFirstTextDisplayed("Notifications")
    }

    @Test
    fun fullNavigationRoundTripSetupToNotificationsToQuickSettingsToSettingsAndBack() {
        // Close launcher-opened Setup -> Notifications.
        panel.dispatchBack()
        panel.assertFirstTextDisplayed("Notifications")

        // Call flips Notifications -> Quick settings.
        panel.dispatchCall()
        panel.assertFirstTextDisplayed("Quick settings")

        // Pound opens Settings, Back returns to Quick settings.
        panel.dispatchPound()
        panel.assertFirstTextDisplayed("1 Theme")
        panel.dispatchBack()
        panel.assertFirstTextDisplayed("Quick settings")
    }

    @Test
    fun learningGateSuppressesGlobalKeys() {
        KeyLearningState.startLearning()
        panel.dispatchCall()
        // Still on Setup: the gate swallowed Call instead of flipping underneath.
        panel.assertFirstTextDisplayed("Panel setup")
    }

    @Test
    fun interruptionDropsPushedSetupBackToNotifications() {
        // Wave-1 `interruption inside setup resets and drops the return page`,
        // re-homed onto the real navigator: a non-own-jump pause pops to root.
        panel.interruptAndResume()
        panel.assertTextAbsent("Panel setup")
        panel.assertFirstTextDisplayed("Notifications")
    }

    @Test
    fun setupHashHintPushesTheSettingsScreen() {
        panel.clickHashHint()
        panel.assertFirstTextDisplayed("1 Theme")
    }

    @Test
    fun secondPoundKeyPopsBackToTheRoot() {
        // The Settings hint bar's `# Close` calls this exact handleKey(Pound) path;
        // JVM-side, a post-retarget wrapper's hint bar never gets laid out (see
        // ledger), so the toggle is pinned through the hardware input and the hint's
        // logic through AppControllerTest + the Setup-hint E2E above.
        panel.dispatchPound()
        panel.assertFirstTextDisplayed("1 Theme")
        panel.dispatchPound()
        panel.assertFirstTextDisplayed("Notifications")
        panel.assertTextAbsent("5 Panel button")
    }

    @Test
    fun theHeaderClockTicksEveryThirtySeconds() {
        panel.dispatchBack()
        val first = clock.millis()
        val firstLabel = "  " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(first))
        panel.assertFirstTextDisplayed(firstLabel, substring = true)

        // The application clock moves, then the view model's 30 s tick fires.
        TestAppModule.clock.advanceByMillis(60_000)
        panel.advanceMainLooperThirtySecondsAndWait()

        val secondLabel = "  " +
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(first + 60_000))
        panel.assertFirstTextDisplayed(secondLabel, substring = true)
        panel.assertTextCount(firstLabel, 0, substring = true)
    }
}
