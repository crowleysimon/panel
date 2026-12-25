package com.crowleysimon.panel.testing.robots.onboarding

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
import com.crowleysimon.panel.testing.robots.ComposeRobot

private fun createLauncherPanelRule(): AndroidComposeTestRule<ActivityScenarioRule<PanelActivity>, PanelActivity> {
    val launcherIntent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setClassName(
            ApplicationProvider.getApplicationContext<Context>().packageName,
            PanelActivity::class.java.name,
        )
    val scenarioRule = ActivityScenarioRule<PanelActivity>(launcherIntent)
    return androidx.compose.ui.test.junit4.v2.AndroidComposeTestRule(scenarioRule) { rule ->
        var activity: PanelActivity? = null
        rule.scenario.onActivity { activity = it }
        requireNotNull(activity) { "PanelActivity was not launched" }
    }
}

/** Owns the granted-launcher intent and its real activity/Compose interactions. */
class OnboardingLaunchRobot : ComposeRobot<AndroidComposeTestRule<ActivityScenarioRule<PanelActivity>, PanelActivity>>(
    createLauncherPanelRule(),
) {
    fun assertText(text: String) = withCompose { onNodeWithText(text).assertIsDisplayed() }

    fun assertFirstTextDisplayed(text: String) = withCompose {
        onAllNodesWithText(text).onFirst().assertIsDisplayed()
    }

    fun assertAbsent(text: String) = withCompose { onNodeWithText(text).assertDoesNotExist() }

    fun assertTextCount(text: String, count: Int) = withCompose {
        onAllNodesWithText(text).assertCountEquals(count)
    }

    fun openSetupFromSettings() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_7)
        composeRule.awaitListFocus("setup_row_0")
    }

    fun awaitSettingsFocus() = composeRule.awaitListFocus("row_${RowIds.THEME}")

    fun assertSelected(tag: String) = withCompose { onNodeWithTag(tag).assertIsSelected() }

    fun pressBack() {
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    fun awaitTextPresent(text: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun recreateAndWait() {
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
    }
}
