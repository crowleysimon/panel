package com.crowleysimon.panel

import android.view.KeyEvent
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.crowleysimon.panel.di.TestAppModule
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.testing.robots.NotificationsRobot
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.QuickSettingsRobot
import com.crowleysimon.panel.testing.robots.SettingsRobot
import com.crowleysimon.panel.testing.robots.SetupRobot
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
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class PanelActivityFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val panel = PanelActivityRobot()

    private val setup = SetupRobot(panel)
    private val notifications = NotificationsRobot(panel)
    private val quickSettings = QuickSettingsRobot(panel)
    private val settings = SettingsRobot(panel)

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
        setup.assertSetupTitleDisplayed()
    }

    @Test
    fun callKeyPopsToRootAndFlipsToQuickSettings() {
        panel.dispatchKey(KeyEvent.KEYCODE_CALL)
        quickSettings.assertQuickSettingsTitleDisplayed()
    }

    @Test
    fun poundKeyPushesTheSettingsScreen() {
        panel.dispatchKey(KeyEvent.KEYCODE_POUND)
        // "Settings" alone is ambiguous (the Setup hint bar renders that label too):
        // assert Settings-only content, and that the pushed Setup screen is gone.
        settings.assertThemeRowDisplayed()
        panel.composeRule.onNodeWithTextOrAbsent("5 Panel button")
    }

    @Test
    fun settingsJumpRowStartsTheSystemSettingsIntent() {
        panel.dispatchKey(KeyEvent.KEYCODE_POUND)
        panel.composeRule.onAllNodesWithText("Wi-Fi", substring = true).onFirst().performClick()
        val started = panel.nextAppIntent()
        assertNotNull(started)
        assertEquals(android.provider.Settings.ACTION_WIFI_SETTINGS, started?.action)
    }

    @Test
    fun backKeyClosesLauncherSetupBackToNotifications() {
        // Re-homes wave-1's machine test `setup opened from launcher closes on back`.
        panel.dispatchKey(KeyEvent.KEYCODE_BACK)
        notifications.assertNotificationsTitleDisplayed()
    }

    @Test
    fun fullNavigationRoundTripSetupToNotificationsToQuickSettingsToSettingsAndBack() {
        // Close launcher-opened Setup -> Notifications.
        panel.dispatchKey(KeyEvent.KEYCODE_BACK)
        notifications.assertNotificationsTitleDisplayed()

        // Call flips Notifications -> Quick settings.
        panel.dispatchKey(KeyEvent.KEYCODE_CALL)
        quickSettings.assertQuickSettingsTitleDisplayed()

        // Pound opens Settings, Back returns to Quick settings.
        panel.dispatchKey(KeyEvent.KEYCODE_POUND)
        settings.assertThemeRowDisplayed()
        panel.dispatchKey(KeyEvent.KEYCODE_BACK)
        quickSettings.assertQuickSettingsTitleDisplayed()
    }

    @Test
    fun learningGateSuppressesGlobalKeys() {
        KeyLearningState.startLearning()
        panel.dispatchKey(KeyEvent.KEYCODE_CALL)
        // Still on Setup: the gate swallowed Call instead of flipping underneath.
        setup.assertSetupTitleDisplayed()
    }

    @Test
    fun interruptionDropsPushedSetupBackToNotifications() {
        // Wave-1 `interruption inside setup resets and drops the return page`,
        // re-homed onto the real navigator: a non-own-jump pause pops to root.
        panel.interruptAndResume()
        setup.assertSetupTitleAbsent()
        notifications.assertNotificationsTitleDisplayed()
    }

    @Test
    fun setupHashHintPushesTheSettingsScreen() {
        setup.clickHashHint()
        settings.assertThemeRowDisplayed()
    }

    @Test
    fun secondPoundKeyPopsBackToTheRoot() {
        // The Settings hint bar's `# Close` calls this exact handleKey(Pound) path;
        // JVM-side, a post-retarget wrapper's hint bar never gets laid out (see
        // ledger), so the toggle is pinned through the hardware input and the hint's
        // logic through AppControllerTest + the Setup-hint E2E above.
        panel.dispatchKey(KeyEvent.KEYCODE_POUND)
        settings.assertThemeRowDisplayed()
        panel.dispatchKey(KeyEvent.KEYCODE_POUND)
        notifications.assertNotificationsTitleDisplayed()
        panel.composeRule.onNodeWithTextOrAbsent("5 Panel button")
    }

    @Test
    fun theHeaderClockTicksEveryThirtySeconds() {
        panel.dispatchKey(KeyEvent.KEYCODE_BACK)
        val first = clock.millis()
        val firstLabel = "  " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(first))
        panel.assertHeaderTimeDisplayed(firstLabel)

        // The application clock moves, then the view model's 30 s tick fires.
        TestAppModule.clock.advanceByMillis(60_000)
        panel.advanceMainLooper(Duration.ofSeconds(30))

        val secondLabel = "  " +
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(first + 60_000))
        panel.assertHeaderTimeDisplayed(secondLabel)
        panel.assertHeaderTimeAbsent(firstLabel)
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onNodeWithTextOrAbsent(text: String) {
        onAllNodesWithText(text).fetchSemanticsNodes().let { nodes ->
            org.junit.Assert.assertTrue("expected '$text' to be absent", nodes.isEmpty())
        }
    }
}
