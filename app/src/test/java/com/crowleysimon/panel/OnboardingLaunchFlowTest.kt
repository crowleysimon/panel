package com.crowleysimon.panel

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.testing.robots.NotificationsRobot
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.SettingsRobot
import com.crowleysimon.panel.testing.robots.SetupRobot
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

    @get:Rule(order = 2)
    val panel = PanelActivityRobot.withLauncherIntent()

    private val setup = SetupRobot(panel)
    private val notifications = NotificationsRobot(panel)
    private val settings = SettingsRobot(panel)

    private fun context(): Context = ApplicationProvider.getApplicationContext()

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
        notifications.assertEmptyStateDisplayed()
        notifications.assertNotificationsTitleDisplayed()
        setup.assertSetupTitleAbsent()
    }

    @Test
    fun setupRemainsReachableFromSettingsShowsAllGrantsHeldAndBackUnwindsFullStack() {
        notifications.assertEmptyStateDisplayed()

        // Push Settings via # and open Setup via digit 7 ("Open panel setup").
        setup.openSetupFromSettingsByShortcut()

        // Every grant row shows Granted and zero Pending badges remain.
        setup.assertAllGrantsHeld()
        setup.assertRowSelected(0)

        // Back unwinds Setup -> Settings -> Notifications.
        panel.pressBackDispatcher()
        settings.awaitSettingsFocus()
        setup.assertSetupTitleAbsent()

        panel.pressBackDispatcher()
        notifications.awaitEmptyState()
        notifications.assertEmptyStateDisplayed()
        settings.assertThemeRowAbsent()
    }

    @Test
    fun recreatingAfterLauncherSkipKeepsNotificationsAndDoesNotPushSetup() {
        notifications.assertEmptyStateDisplayed()

        panel.recreate()
        panel.waitForIdle()

        notifications.assertEmptyStateDisplayed()
        setup.assertSetupTitleAbsent()
    }
}
