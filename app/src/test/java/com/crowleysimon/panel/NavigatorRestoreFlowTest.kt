package com.crowleysimon.panel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.activity.NavigatorRestoreRobot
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
    val composeRule = PanelActivityRobot()

    private val navigator = NavigatorRestoreRobot(composeRule)

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun resetLearning() {
        KeyLearningState.startLearning()
        KeyLearningState.stopLearning()
    }

    private fun string(id: Int): String =
        ApplicationProvider.getApplicationContext<Context>().getString(id)

    @Test
    fun pushedSettingsRestoresAfterRecreation() {
        navigator.openSettings()
        navigator.assertFirstTextDisplayed(THEME_ROW)

        navigator.recreateAndWait()

        navigator.assertFirstTextDisplayed(THEME_ROW)
    }

    @Test
    fun flippedRootPageRestoresAfterRecreation() {
        navigator.flipToQuickSettings()
        navigator.assertFirstTextDisplayed(string(R.string.title_quick_settings))

        navigator.recreateAndWait()

        navigator.assertFirstTextDisplayed(string(R.string.title_quick_settings))
    }

    private companion object {
        const val THEME_ROW = "1 Theme"
    }
}
