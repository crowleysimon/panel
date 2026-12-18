package com.crowleysimon.panel

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.panel.di.TestAppModule
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.DndOps
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.FakeDndOps
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Clock
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The panel activity's own lifecycle: a category-less create (A3), an
 * interruption resetting a flipped page (A7), own-jump preservation of the
 * pushed stack and the page (A8), the `onNewIntent` relaunch wiring (A9), and
 * the root's per-page selection memory (F4).
 *
 * It launches with an explicit component and **no CATEGORY_LAUNCHER** — the
 * create path every other flow test skips, since they all get the launcher
 * intent and start on Setup.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class PanelLifecycleFlowTest {

    private val launchIntent = Intent(Intent.ACTION_MAIN)
        .setClassName(
            ApplicationProvider.getApplicationContext<Context>().packageName,
            "com.crowleysimon.panel.panel.PanelActivity",
        )

    private val scenarioRule = ActivityScenarioRule<PanelActivity>(launchIntent)

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = AndroidComposeTestRule(scenarioRule) { rule ->
        var activity: PanelActivity? = null
        rule.scenario.onActivity { activity = it }
        requireNotNull(activity) { "PanelActivity was not launched" }
    }

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var dnd: DndOps

    @Inject
    lateinit var clock: Clock

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context().getString(id)

    private fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        composeRule.waitForIdle()
    }

    private fun item(key: String, title: String) = NotificationItem(
        key = key,
        appName = "ProbeApp",
        icon = null,
        title = title,
        body = "body of $title",
        postTime = clock.millis(),
    )

    private fun grantListenerAccess() {
        Settings.Secure.putString(
            context().contentResolver,
            "enabled_notification_listeners",
            "${context().packageName}/$INTERCEPTOR_CLASS",
        )
        interruptAndResume()
    }

    private fun interruptAndResume() {
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    @Test
    fun aCategoryLessCreateLandsOnNotificationsInsteadOfSetup() {
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.title_setup)).assertDoesNotExist()
    }

    @Test
    fun anInterruptionWhileQuickSettingsIsFlippedResetsThePage() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()

        interruptAndResume()

        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.title_quick_settings)).assertDoesNotExist()
    }

    @Test
    fun anOwnJumpFromSettingsSurvivesAnInterruption() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        repeat(2) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.onNodeWithTag("row_${RowIds.JUMP_WIFI}").assertIsSelected()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)   // own jump

        interruptAndResume()

        // The pushed Settings screen is still on the stack, not dropped to the root.
        composeRule.onAllNodesWithText(THEME_ROW).onFirst().assertIsDisplayed()
    }

    @Test
    fun anOwnJumpFromQuickSettingsPreservesThePage() {
        (dnd as FakeDndOps).access = false
        interruptAndResume()                                        // rebuild rows without the grant

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")
        repeat(FOUR_DOWNS) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.onNodeWithTag("row_${RowIds.DND}").assertIsSelected()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)   // own jump to the grant

        interruptAndResume()

        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()
    }

    @Test
    fun aNewIntentRelaunchFlipsTheVisiblePanelOnceAndDebouncesTheSecondPress() {
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()

        relaunchWith(relaunchIntent())
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()

        // The production 300 ms debounce against the fixed graph clock: the second
        // press at the same instant is swallowed.
        relaunchWith(relaunchIntent())
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()
    }

    @Test
    fun aNewIntentRelaunchPopsSettingsSoThePageFlipIsVisible() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.onAllNodesWithText(THEME_ROW).onFirst().assertIsDisplayed()

        relaunchWith(relaunchIntent())

        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()
        composeRule.onNodeWithText(THEME_ROW).assertDoesNotExist()
    }

    @Test
    fun aNewIntentRelaunchWhilePausedFlipsTheVisiblePanel() {
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()

        // A singleTask relaunch of the resumed activity pauses it, delivers the new
        // intent and resumes it: onPause -> onNewIntent -> onResume (no onStop).
        // The pause must not reset the session, or the intent cannot flip it.
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        composeRule.activityRule.scenario.onActivity { activity ->
            ON_NEW_INTENT.invoke(activity, relaunchIntent())
        }
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()
    }

    @Test
    fun aNewIntentWhileStoppedIsAFreshSummonNotAFlip() {
        relaunchWith(relaunchIntent())
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()

        // Move past the 300 ms debounce so it cannot mask the visibility guard.
        TestAppModule.clock.advanceByMillis(400)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        relaunchWith(relaunchIntent())
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
    }

    @Test
    fun eachRootPageKeepsItsSelectionAcrossAFlip() {
        grantListenerAccess()
        seed(item("a", ALPHA), item("b", BETA), item("c", GAMMA))
        composeRule.awaitListFocus("notif_a")
        repeat(2) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.onNodeWithTag("notif_c").assertIsSelected()

        TestAppModule.clock.advanceByMillis(400)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)          // flip to Quick settings
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()

        TestAppModule.clock.advanceByMillis(400)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)          // flip back

        composeRule.onNodeWithTag("notif_c").assertIsSelected()
    }

    private fun relaunchIntent(): Intent = Intent(Intent.ACTION_MAIN)
        .setClassName(
            ApplicationProvider.getApplicationContext<Context>().packageName,
            "com.crowleysimon.panel.panel.PanelActivity",
        )

    /**
     * `onNewIntent` is protected — the framework is its only caller and the test
     * scenario has no way to deliver a new intent — so it is reached by name, as
     * the sibling tests reach `KeyInterceptor.onKeyEvent`. What runs behind it is
     * production: `setIntent`, the shared state machine and the compose tree.
     */
    private fun relaunchWith(intent: Intent) {
        composeRule.runOnUiThread { ON_NEW_INTENT.invoke(composeRule.activity, intent) }
        composeRule.waitForIdle()
    }

    private companion object {
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
        const val THEME_ROW = "1 Theme"
        const val FOUR_DOWNS = 4
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val GAMMA = "Gamma"

        val ON_NEW_INTENT = PanelActivity::class.java
            .getDeclaredMethod("onNewIntent", Intent::class.java)
            .apply { isAccessible = true }
    }
}
