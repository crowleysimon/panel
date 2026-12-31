package com.crowleysimon.panel.testing.robots

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.panel.R
import com.crowleysimon.panel.panel.OPEN_CHECK_DELAY_MS
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.awaitListFocus as awaitListFocusOnRule
import com.crowleysimon.panel.testing.dispatchKey as dispatchHardwareKey
import com.crowleysimon.panel.testing.holdHardwareKey
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.nextStartedIntent
import com.crowleysimon.panel.testing.pressHardwareKey
import java.time.Duration
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.Shadows.shadowOf

/**
 * Thin Layer-4 `PanelActivity` driver shared by the per-screen robots.
 *
 * Exposes activity lifecycle, hardware key dispatch, and intent observation only —
 * no generic Compose API pass-through methods. Tests may use [composeRule] directly
 * for one-off assertions.
 */
class PanelActivityRobot(
    val composeRule: AndroidComposeTestRule<ActivityScenarioRule<PanelActivity>, PanelActivity> =
        createAndroidComposeRule<PanelActivity>(),
) : TestRule {

    override fun apply(base: Statement, description: Description): Statement =
        composeRule.apply(base, description)

    val activity: PanelActivity
        get() = composeRule.activity

    val lifecycleState: Lifecycle.State
        get() = activity.lifecycle.currentState

    val isFinishing: Boolean
        get() = activity.isFinishing

    internal val context: Context
        get() = ApplicationProvider.getApplicationContext()

    internal fun string(id: Int, vararg args: Any): String =
        if (args.isEmpty()) context.getString(id) else context.getString(id, *args)

    fun waitForIdle() = composeRule.waitForIdle()

    fun <T> runOnUiThread(action: () -> T): T = composeRule.runOnUiThread(action)

    fun onActivity(action: (PanelActivity) -> Unit) =
        composeRule.activityRule.scenario.onActivity(action)

    fun awaitListFocus(rowTag: String) = composeRule.awaitListFocusOnRule(rowTag)

    fun pressKey(keyCode: Int, repeatCount: Int = 0) =
        composeRule.pressHardwareKey(keyCode, repeatCount)

    fun holdKey(keyCode: Int, repeats: Int) =
        composeRule.holdHardwareKey(keyCode, repeats)

    /** Raw `dispatchKeyEvent` returning whether ACTION_DOWN was consumed. */
    fun dispatchKey(keyCode: Int, repeatCount: Int = 0): Boolean {
        var consumed = false
        runOnUiThread { consumed = activity.dispatchHardwareKey(keyCode, repeatCount) }
        waitForIdle()
        return consumed
    }

    fun pressBackDispatcher() {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
    }

    fun moveTo(state: Lifecycle.State) =
        composeRule.activityRule.scenario.moveToState(state)

    fun interruptAndResume() {
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        waitForIdle()
    }

    /** Scenario recreation with no implicit `waitForIdle()`. */
    fun recreate() = composeRule.activityRule.scenario.recreate()

    /** Guarded in-place activity recreation; lets callers count relaunches accurately. */
    fun recreateActiveActivity(beforeRecreate: () -> Unit = {}) {
        onActivity { current ->
            if (!current.isDestroyed) {
                beforeRecreate()
                current.recreate()
            }
        }
    }

    /** Delivers a singleTask `onNewIntent` to the resumed activity. */
    fun relaunchWithNewIntent() {
        runOnUiThread { ON_NEW_INTENT.invoke(activity, panelIntent()) }
        waitForIdle()
    }

    /** `onPause -> onNewIntent -> onResume`, without `onStop`. */
    fun relaunchWhilePaused() {
        moveTo(Lifecycle.State.STARTED)
        onActivity { current -> ON_NEW_INTENT.invoke(current, panelIntent()) }
        moveTo(Lifecycle.State.RESUMED)
        waitForIdle()
    }

    fun elapseOpenCheck() {
        runOnUiThread {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(OPEN_CHECK_DELAY_MS + 100))
        }
    }

    fun advanceMainLooper(duration: Duration) {
        runOnUiThread { shadowOf(Looper.getMainLooper()).idleFor(duration) }
        waitForIdle()
    }

    fun pumpMainLooper() {
        runOnUiThread { shadowOf(Looper.getMainLooper()).idle() }
        waitForIdle()
    }

    fun nextAppIntent(): Intent? = runOnUiThread { nextAppStartedIntent() }

    fun nextActivityIntent(): Intent? = runOnUiThread { activity.nextStartedIntent() }

    fun peekNextStartedActivityForResult() = shadowOf(activity).peekNextStartedActivityForResult()

    /** Reaches the real controller gate without replacing its navigator or key handling. */
    fun setHardwareShortcutsEnabled(enabled: Boolean) {
        val controller = PanelActivity::class.java.getDeclaredField("controller")
            .apply { isAccessible = true }
            .get(activity)
        controller.javaClass.getDeclaredField("hardwareShortcutsEnabled")
            .apply { isAccessible = true }
            .setBoolean(controller, enabled)
    }

    fun openQuickSettings() {
        pressKey(KeyEvent.KEYCODE_CALL)
        awaitListFocus("row_${RowIds.BRIGHTNESS}")
    }

    fun openSettings() {
        pressKey(KeyEvent.KEYCODE_POUND)
        awaitListFocus("row_${RowIds.THEME}")
    }

    fun assertHeaderTimeDisplayed(timeLabel: String) {
        composeRule.onAllNodesWithText(timeLabel, substring = true).onFirst().assertIsDisplayed()
    }

    fun assertHeaderTimeAbsent(timeLabel: String) {
        val count = composeRule.onAllNodesWithText(timeLabel, substring = true)
            .fetchSemanticsNodes()
            .size
        org.junit.Assert.assertEquals("expected header time '$timeLabel' to be absent", 0, count)
    }

    fun assertNotificationsTitleDisplayed() {
        composeRule.onAllNodesWithText(string(R.string.title_notifications))
            .onFirst()
            .assertIsDisplayed()
    }

    fun assertQuickSettingsTitleDisplayed() {
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings))
            .onFirst()
            .assertIsDisplayed()
    }

    fun assertQuickSettingsTitleAbsent() {
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings))
            .onFirst()
            .assertDoesNotExist()
    }

    companion object {
        private val ON_NEW_INTENT = PanelActivity::class.java
            .getDeclaredMethod("onNewIntent", Intent::class.java)
            .apply { isAccessible = true }

        private fun panelIntent(): Intent = Intent(Intent.ACTION_MAIN)
            .setClassName(
                ApplicationProvider.getApplicationContext<Context>().packageName,
                PanelActivity::class.java.name,
            )

        private fun ruleFor(intent: Intent):
            AndroidComposeTestRule<ActivityScenarioRule<PanelActivity>, PanelActivity> {
            val scenarioRule = ActivityScenarioRule<PanelActivity>(intent)
            return androidx.compose.ui.test.junit4.v2.AndroidComposeTestRule(scenarioRule) { rule ->
                var launched: PanelActivity? = null
                rule.scenario.onActivity { launched = it }
                requireNotNull(launched) { "PanelActivity was not launched" }
            }
        }

        /** Launches `PanelActivity` with `ACTION_MAIN` + `CATEGORY_LAUNCHER`. */
        fun withLauncherIntent(): PanelActivityRobot =
            PanelActivityRobot(ruleFor(panelIntent().addCategory(Intent.CATEGORY_LAUNCHER)))

        /** Launches `PanelActivity` with an explicit component and no `CATEGORY_LAUNCHER`. */
        fun withoutCategory(): PanelActivityRobot =
            PanelActivityRobot(ruleFor(panelIntent()))
    }
}
