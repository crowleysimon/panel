package com.crowleysimon.panel

import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.QuickSettingsRobot
import com.crowleysimon.panel.testing.robots.SettingsRobot
import com.crowleysimon.panel.key.KeyLearningState
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Family §2: the nav stack survives process death and recreation.
 *
 * `Navigator` is a plain `SnapshotStateList` field of the activity, so before
 * the fix every recreation rebuilt `[Panel]` and the launcher entry re-pushed
 * Setup, dropping the user off the pushed Settings screen — the recorded F14
 * NOT-IMPLEMENTED contract violation. The active root page (Notifications vs
 * Quick settings) was reset by the same recreate path.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class NavigatorRestoreFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val panel = PanelActivityRobot()

    private val settings = SettingsRobot(panel)
    private val quickSettings = QuickSettingsRobot(panel)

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
    fun pushedSettingsRestoresAfterRecreation() {
        settings.openSettings()
        settings.assertThemeRowDisplayed()

        panel.recreate()
        panel.waitForIdle()

        settings.assertThemeRowDisplayed()
    }

    @Test
    fun flippedRootPageRestoresAfterRecreation() {
        panel.pressKey(android.view.KeyEvent.KEYCODE_CALL)
        quickSettings.assertQuickSettingsTitleDisplayed()

        panel.recreate()
        panel.waitForIdle()

        quickSettings.assertQuickSettingsTitleDisplayed()
    }
}
