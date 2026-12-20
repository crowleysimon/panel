package com.crowleysimon.panel

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.AndroidComposeTestRule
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
import com.crowleysimon.panel.testing.setAccessibilityGranted
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * End-to-end launcher onboarding flow when all four system grants are already held:
 * a real `ACTION_MAIN` + `CATEGORY_LAUNCHER` launch skips Setup and lands directly
 * on Notifications, Setup remains reachable via `Settings -> 7 Open panel setup`,
 * Back unwinds `Setup -> Settings -> Notifications` cleanly, and recreation preserves
 * the stack without re-pushing Setup.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class OnboardingLaunchFlowTest {

    private val launcherIntent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setClassName(
            ApplicationProvider.getApplicationContext<Context>().packageName,
            PanelActivity::class.java.name,
        )

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val allGrantsRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                holdEveryGrant()
                try {
                    base.evaluate()
                } finally {
                    setAccessibilityGranted(false)
                }
            }
        }
    }

    private val scenarioRule = ActivityScenarioRule<PanelActivity>(launcherIntent)

    @get:Rule(order = 2)
    val composeRule = AndroidComposeTestRule(scenarioRule) { rule ->
        var activity: PanelActivity? = null
        rule.scenario.onActivity { activity = it }
        requireNotNull(activity) { "PanelActivity was not launched" }
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context().getString(id)

    private fun pressBack() {
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun holdEveryGrant() {
        val ctx = context()
        setAccessibilityGranted(true)
        Settings.Secure.putString(
            ctx.contentResolver,
            "enabled_notification_listeners",
            "${ctx.packageName}/com.crowleysimon.panel.notifications.NotificationListener",
        )
        shadowOf(ctx.getSystemService(NotificationManager::class.java))
            .setNotificationPolicyAccessGranted(true)
        shadowOf(ctx.getSystemService(AppOpsManager::class.java)).setMode(
            AppOpsManager.OPSTR_WRITE_SETTINGS,
            AppOpsManager.MODE_ALLOWED,
            ctx.packageName,
            -1,
        )
    }

    @Test
    fun launcherEntryWithAllGrantsHeldSkipsSetupAndLandsOnNotifications() {
        // Empty state is unique to granted Notifications and never appears on Setup.
        composeRule.onNodeWithText(string(R.string.notifications_empty)).assertIsDisplayed()
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.title_setup)).assertDoesNotExist()
    }

    @Test
    fun setupRemainsReachableFromSettingsShowsAllGrantsHeldAndBackUnwindsFullStack() {
        composeRule.onNodeWithText(string(R.string.notifications_empty)).assertIsDisplayed()

        // Push Settings via # and open Setup via digit 7 ("Open panel setup").
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_7)
        composeRule.awaitListFocus("setup_row_0")

        // Every grant row shows Granted and zero Pending badges remain.
        composeRule.onAllNodesWithText(string(R.string.setup_granted)).assertCountEquals(4)
        composeRule.onAllNodesWithText(string(R.string.setup_pending)).assertCountEquals(0)
        composeRule.onNodeWithTag("setup_row_0").assertIsSelected()

        // Back unwinds Setup -> Settings -> Notifications.
        pressBack()
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        composeRule.onNodeWithText(string(R.string.title_setup)).assertDoesNotExist()

        pressBack()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(string(R.string.notifications_empty))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(string(R.string.notifications_empty)).assertIsDisplayed()
        composeRule.onNodeWithText(THEME_ROW).assertDoesNotExist()
    }

    @Test
    fun recreatingAfterLauncherSkipKeepsNotificationsAndDoesNotPushSetup() {
        composeRule.onNodeWithText(string(R.string.notifications_empty)).assertIsDisplayed()

        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.notifications_empty)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.title_setup)).assertDoesNotExist()
    }

    private companion object {
        const val THEME_ROW = "1 Theme"
    }
}
