package com.crowleysimon.panel.testing.robots

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.lifecycle.Lifecycle
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.testing.dispatchKey
import com.crowleysimon.panel.testing.pressHardwareKey
import com.crowleysimon.panel.testing.holdHardwareKey
import com.crowleysimon.panel.testing.awaitListFocus
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Compose mechanics live here; every screen's fixtures and behavior stay in its robot. */
open class ComposeRobot<R : ComposeTestRule>(protected val composeRule: R) : TestRule {
    final override fun apply(base: Statement, description: Description): Statement = composeRule.apply(base, description)

    fun setContent(content: @Composable () -> Unit) {
        check(composeRule is ComposeContentTestRule) { "This host supplies its own Compose content" }
        composeRule.setContent(content)
    }

    /** Exact matcher operations in robots only, never in test classes. */
    fun <T> withCompose(action: R.() -> T): T = composeRule.action()
    fun <T> runOnIdle(action: () -> T): T = composeRule.runOnIdle(action)
    fun <T> runOnUiThread(action: () -> T): T = composeRule.runOnUiThread(action)
    fun waitForIdle() = composeRule.waitForIdle()
    fun waitUntil(timeoutMillis: Long = 5_000, condition: () -> Boolean) = composeRule.waitUntil(timeoutMillis, condition)
    fun awaitAnyText(text: String, substring: Boolean = false, timeoutMillis: Long = 5_000) =
        composeRule.waitUntilAtLeastOneExists(hasText(text, substring = substring), timeoutMillis)
    fun awaitExactText(text: String, substring: Boolean = false, timeoutMillis: Long = 5_000) =
        composeRule.waitUntilExactlyOneExists(hasText(text, substring = substring), timeoutMillis)
    fun awaitDescription(description: String, timeoutMillis: Long = 5_000) =
        composeRule.waitUntilAtLeastOneExists(hasContentDescription(description), timeoutMillis)
    fun textCount(text: String, substring: Boolean = false) =
        withCompose { onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().size }
    fun assertTextDisplayed(text: String, substring: Boolean = false) = withCompose {
        onNodeWithText(text, substring = substring).assertIsDisplayed()
    }
    fun assertTextExists(text: String) = withCompose { onNodeWithText(text).assertExists() }
    fun assertTextAbsent(text: String) = withCompose { onNodeWithText(text).assertDoesNotExist() }
    fun assertTagDisplayed(tag: String) = withCompose { onNodeWithTag(tag).assertIsDisplayed() }
    fun assertTagExists(tag: String) = withCompose { onNodeWithTag(tag).assertExists() }
    fun assertTagAbsent(tag: String) = withCompose { onNodeWithTag(tag).assertDoesNotExist() }
    fun assertTagSelected(tag: String) = withCompose { onNodeWithTag(tag).assertIsSelected() }
    fun assertTagFocused(tag: String) = withCompose { onNodeWithTag(tag).assertIsFocused() }
    fun assertTagNotFocused(tag: String) = withCompose { onNodeWithTag(tag).assertIsNotFocused() }
    fun clickText(text: String, substring: Boolean = false) = withCompose {
        onNodeWithText(text, substring = substring).performClick()
    }
    fun clickTag(tag: String) = withCompose { onNodeWithTag(tag).performClick() }
    fun focusTag(tag: String) = withCompose { onNodeWithTag(tag).requestFocus() }
    fun pressedKey(key: Key, tag: String? = null) = withCompose {
        (if (tag == null) onRoot() else onNodeWithTag(tag)).performKeyInput { pressKey(key) }
    }
}

/** The isolated host used by the screen's original JVM tests. */
open class ScreenTestHarness : ComposeRobot<ComposeContentTestRule>(createComposeRule())

/** The real PanelActivity host, with the original focused-list and hardware helpers. */
class PanelActivityRobot : ComposeRobot<
    androidx.compose.ui.test.junit4.AndroidComposeTestRule<ActivityScenarioRule<PanelActivity>, PanelActivity>
>(createAndroidComposeRule<PanelActivity>()) {
    val activity: PanelActivity get() = composeRule.activity

    fun awaitListFocus(tag: String) = composeRule.awaitListFocus(tag)
    fun hardwareKey(keyCode: Int, repeatCount: Int = 0) = composeRule.pressHardwareKey(keyCode, repeatCount)
    fun heldHardwareKey(keyCode: Int, repeats: Int) = composeRule.holdHardwareKey(keyCode, repeats)
    fun dispatchPanelKey(keyCode: Int) = runOnUiThread { activity.dispatchKey(keyCode) }
    fun recreateActivity() = composeRule.activityRule.scenario.recreate()
    fun moveActivityTo(state: Lifecycle.State) = composeRule.activityRule.scenario.moveToState(state)
    fun onActivity(action: (PanelActivity) -> Unit) = composeRule.activityRule.scenario.onActivity(action)
}

abstract class ScreenRobot<I : ComposeRobot<*>>(protected val driver: I) {
    fun <T> withCompose(action: ComposeTestRule.() -> T): T = driver.withCompose { this.action() }
    fun <T> runOnIdle(action: () -> T): T = driver.runOnIdle(action)
    fun <T> runOnUiThread(action: () -> T): T = driver.runOnUiThread(action)
    fun waitForIdle() = driver.waitForIdle()
    fun waitUntil(timeoutMillis: Long = 5_000, condition: () -> Boolean) = driver.waitUntil(timeoutMillis, condition)
    fun awaitAnyText(text: String, substring: Boolean = false, timeoutMillis: Long = 5_000) =
        driver.awaitAnyText(text, substring, timeoutMillis)
    fun awaitExactText(text: String, substring: Boolean = false, timeoutMillis: Long = 5_000) =
        driver.awaitExactText(text, substring, timeoutMillis)
    fun awaitDescription(description: String, timeoutMillis: Long = 5_000) =
        driver.awaitDescription(description, timeoutMillis)
    fun textCount(text: String, substring: Boolean = false) = driver.textCount(text, substring)
    fun assertTextDisplayed(text: String, substring: Boolean = false) = driver.assertTextDisplayed(text, substring)
    fun assertTextAbsent(text: String) = driver.assertTextAbsent(text)
    fun assertTextExists(text: String) = driver.assertTextExists(text)
    fun assertTagDisplayed(tag: String) = driver.assertTagDisplayed(tag)
    fun assertTagExists(tag: String) = driver.assertTagExists(tag)
    fun assertTagAbsent(tag: String) = driver.assertTagAbsent(tag)
    fun assertTagSelected(tag: String) = driver.assertTagSelected(tag)
    fun assertTagFocused(tag: String) = driver.assertTagFocused(tag)
    fun assertTagNotFocused(tag: String) = driver.assertTagNotFocused(tag)
    fun clickText(text: String, substring: Boolean = false) = driver.clickText(text, substring)
    fun clickTag(tag: String) = driver.clickTag(tag)
    fun focusTag(tag: String) = driver.focusTag(tag)
    fun pressedKey(key: Key, tag: String? = null) = driver.pressedKey(key, tag)
}
