package com.crowleysimon.panel

import android.content.Context
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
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
    val composeRule = createAndroidComposeRule<PanelActivity>()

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

    /** The launcher entry lands on Setup; `#` pops to the root and pushes Settings. */
    private fun openSettings() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
    }

    @Test
    fun pushedSettingsRestoresAfterRecreation() {
        openSettings()
        composeRule.onAllNodesWithText(THEME_ROW).onFirst().assertIsDisplayed()

        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText(THEME_ROW).onFirst().assertIsDisplayed()
    }

    @Test
    fun flippedRootPageRestoresAfterRecreation() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()

        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()
    }

    private companion object {
        const val THEME_ROW = "1 Theme"
    }
}
