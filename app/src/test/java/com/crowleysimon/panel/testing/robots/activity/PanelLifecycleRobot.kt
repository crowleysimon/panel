package com.crowleysimon.panel.testing.robots.activity

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
import com.crowleysimon.panel.testing.robots.ComposeRobot

private fun createPanelLifecycleRule(): AndroidComposeTestRule<ActivityScenarioRule<PanelActivity>, PanelActivity> {
    val launchIntent = Intent(Intent.ACTION_MAIN)
        .setClassName(
            ApplicationProvider.getApplicationContext<Context>().packageName,
            "com.crowleysimon.panel.panel.PanelActivity",
        )
    val scenarioRule = ActivityScenarioRule<PanelActivity>(launchIntent)
    return androidx.compose.ui.test.junit4.v2.AndroidComposeTestRule(scenarioRule) { rule ->
        var activity: PanelActivity? = null
        rule.scenario.onActivity { activity = it }
        requireNotNull(activity) { "PanelActivity was not launched" }
    }
}

/** Owns the category-less activity factory and the lifecycle delivery paths. */
class PanelLifecycleRobot : ComposeRobot<AndroidComposeTestRule<ActivityScenarioRule<PanelActivity>, PanelActivity>>(
    createPanelLifecycleRule(),
) {
    fun pressCall() = composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)

    fun pressPound() = composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)

    fun pressCenter() = composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

    fun pressDown(repeats: Int) {
        repeat(repeats) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
    }

    fun awaitListFocus(tag: String) = composeRule.awaitListFocus(tag)

    fun assertFirstTextDisplayed(text: String) = withCompose {
        onAllNodesWithText(text).onFirst().assertIsDisplayed()
    }

    fun assertSelected(tag: String) = withCompose { onNodeWithTag(tag).assertIsSelected() }

    fun assertAbsent(text: String) = withCompose { onNodeWithText(text).assertDoesNotExist() }

    fun interruptAndResume() {
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    fun moveTo(state: Lifecycle.State) {
        composeRule.activityRule.scenario.moveToState(state)
    }

    /** Delivers the same resumed-activity reflection path as the original test. */
    fun relaunchWithNewIntent() {
        composeRule.runOnUiThread { ON_NEW_INTENT.invoke(composeRule.activity, relaunchIntent()) }
        composeRule.waitForIdle()
    }

    /** onPause -> onNewIntent -> onResume, without onStop. */
    fun relaunchWhilePaused() {
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        composeRule.activityRule.scenario.onActivity { activity ->
            ON_NEW_INTENT.invoke(activity, relaunchIntent())
        }
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    private fun relaunchIntent(): Intent = Intent(Intent.ACTION_MAIN)
        .setClassName(
            ApplicationProvider.getApplicationContext<Context>().packageName,
            "com.crowleysimon.panel.panel.PanelActivity",
        )

    private companion object {
        val ON_NEW_INTENT = PanelActivity::class.java
            .getDeclaredMethod("onNewIntent", Intent::class.java)
            .apply { isAccessible = true }
    }
}
