package com.crowleysimon.panel

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.testing.robots.onboarding.OnboardingLaunchRobot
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
    val onboarding = OnboardingLaunchRobot()

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context().getString(id)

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
        onboarding.assertText(string(R.string.notifications_empty))
        onboarding.assertFirstTextDisplayed(string(R.string.title_notifications))
        onboarding.assertAbsent(string(R.string.title_setup))
    }

    @Test
    fun setupRemainsReachableFromSettingsShowsAllGrantsHeldAndBackUnwindsFullStack() {
        onboarding.assertText(string(R.string.notifications_empty))

        // Push Settings via # and open Setup via digit 7 ("Open panel setup").
        onboarding.openSetupFromSettings()

        // Every grant row shows Granted and zero Pending badges remain.
        onboarding.assertTextCount(string(R.string.setup_granted), 4)
        onboarding.assertTextCount(string(R.string.setup_pending), 0)
        onboarding.assertSelected("setup_row_0")

        // Back unwinds Setup -> Settings -> Notifications.
        onboarding.pressBack()
        onboarding.awaitSettingsFocus()
        onboarding.assertAbsent(string(R.string.title_setup))

        onboarding.pressBack()
        onboarding.awaitTextPresent(string(R.string.notifications_empty))
        onboarding.assertText(string(R.string.notifications_empty))
        onboarding.assertAbsent(THEME_ROW)
    }

    @Test
    fun recreatingAfterLauncherSkipKeepsNotificationsAndDoesNotPushSetup() {
        onboarding.assertText(string(R.string.notifications_empty))

        onboarding.recreateAndWait()

        onboarding.assertText(string(R.string.notifications_empty))
        onboarding.assertAbsent(string(R.string.title_setup))
    }

    private companion object {
        const val THEME_ROW = "1 Theme"
    }
}
