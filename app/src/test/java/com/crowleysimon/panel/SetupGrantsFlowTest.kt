package com.crowleysimon.panel

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.nextStartedIntent
import com.crowleysimon.panel.testing.pressHardwareKey
import com.crowleysimon.panel.testing.setAccessibilityGranted
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Setup rows, each opened with the real keypad.
 *
 * `KeyLearningFlowTest` covers the learning flow itself and reads row 0's
 * status; nothing else drives rows 0-3 as *actions*, so nothing pins which
 * system screen each one actually opens — which is the whole point of the page.
 * The launcher-entry tests cover the other half: Panel stays visible in the
 * launcher even after onboarding completes, opening Setup only when grants are
 * incomplete and opening the Panel directly once every grant is held.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class SetupGrantsFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @javax.inject.Inject
    lateinit var permissionChecker: com.crowleysimon.panel.settings.PermissionChecker

    @javax.inject.Inject
    lateinit var settingsStore: SettingsStore

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        KeyLearningState.startLearning()
        KeyLearningState.stopLearning()
    }

    private fun string(id: Int, vararg args: Any): String =
        if (args.isEmpty()) {
            ApplicationProvider.getApplicationContext<android.content.Context>().getString(id)
        } else {
            ApplicationProvider.getApplicationContext<android.content.Context>()
                .getString(id, *args)
        }

    private fun focusRow(index: Int) {
        composeRule.awaitListFocus("setup_row_0")
        repeat(index) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        // `awaitListFocus` only proves the list is live; assert which row is
        // selected, which is what the row-N tests depend on.
        composeRule.onNodeWithTag("setup_row_$index").assertIsSelected()
    }

    private fun nextIntent(): Intent? {
        var started: Intent? = null
        composeRule.runOnUiThread { started = composeRule.activity.nextStartedIntent() }
        return started
    }

    @Test
    fun `row 1 opens the notification-listener settings`() {
        focusRow(0)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(
            android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
            nextIntent()?.action,
        )
    }

    @Test
    fun `row 2 opens the do-not-disturb access screen`() {
        focusRow(1)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(
            android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS,
            nextIntent()?.action,
        )
    }

    @Test
    fun `row 3 opens this app's write-settings page, not the list`() {
        focusRow(2)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        val intent = nextIntent()
        assertEquals(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, intent?.action)
        assertEquals(
            "package:" + ApplicationProvider
                .getApplicationContext<android.content.Context>().packageName,
            intent?.data?.toString(),
        )
    }

    @Test
    fun `row 4 opens the accessibility settings`() {
        focusRow(3)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS, nextIntent()?.action)
    }

    @Test
    fun `the accessibility grant reads the platform's short flattened service id`() {
        // The platform reports a service inside the app's own package by a *short*
        // flattened id, "pkg/.Class" — a Robolectric-measured platform fact, not
        // something this test asserts. What is production is that
        // `PermissionChecker` compares by component rather than by string prefix,
        // so that short form is recognised and the grant reads as held.
        val info = android.accessibilityservice.AccessibilityServiceInfo()
        android.accessibilityservice.AccessibilityServiceInfo::class.java
            .getMethod("setComponentName", android.content.ComponentName::class.java)
            .invoke(
                info,
                android.content.ComponentName(
                    ApplicationProvider.getApplicationContext<android.content.Context>().packageName,
                    "com.crowleysimon.panel.key.KeyInterceptor",
                ),
            )

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val accessibilityManager =
            context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        val shadow = org.robolectric.Shadows.shadowOf(accessibilityManager)
        shadow.setEnabled(true)
        shadow.setEnabledAccessibilityServiceList(listOf(info))

        assertTrue(
            "the enabled service must satisfy the accessibility grant",
            permissionChecker.check().accessibilityEnabled,
        )
    }

    @Test
    fun `the launcher icon stays enabled after onboarding and key learning`() {
        val appContext = ApplicationProvider
            .getApplicationContext<android.content.Context>()
        val packageManager = appContext.packageManager
        val activity = android.content.ComponentName(
            appContext.packageName,
            PanelActivity::class.java.name,
        )

        holdEveryGrant()
        runBlocking { settingsStore.setConfiguredKeyCode(KeyEvent.KEYCODE_MENU) }
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.waitForIdle()

        assertFalse(
            "PanelActivity must never disable its launcher component",
            packageManager.getComponentEnabledSetting(activity) ==
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        )
    }

    @Test
    fun `a digit activates the grant row it selects`() {
        composeRule.awaitListFocus("setup_row_0")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_1)

        composeRule.onNodeWithTag("setup_row_0").assertIsSelected()
        assertEquals(
            android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
            nextIntent()?.action,
        )
    }

    @Test
    fun `a digit starts learning on the panel-button row once accessibility is on`() {
        setAccessibilityGranted(true)
        composeRule.activityRule.scenario.onActivity { it.recreate() }
        composeRule.waitForIdle()

        composeRule.awaitListFocus("setup_row_0")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_5)

        composeRule.onNodeWithTag("setup_row_4").assertIsSelected()
        assertTrue(KeyLearningState.learning.value)
    }

    @Test
    fun `the panel-button row opens accessibility without learning while it is off`() {
        setAccessibilityGranted(false)
        composeRule.activityRule.scenario.onActivity { it.recreate() }
        composeRule.waitForIdle()

        composeRule.awaitListFocus("setup_row_0")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_5)

        composeRule.onNodeWithTag("setup_row_4").assertIsSelected()
        assertFalse(
            "learning must not start without the accessibility service",
            KeyLearningState.learning.value,
        )
        assertEquals(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS, nextIntent()?.action)
    }

    /**
     * Turns on all four grants through the real system seams the checker reads,
     * so `onboardingComplete` becomes true without stubbing the checker itself.
     */
    private fun holdEveryGrant() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        setAccessibilityGranted(true)

        // The notification listener, as the platform reports enabled listeners.
        android.provider.Settings.Secure.putString(
            context.contentResolver,
            "enabled_notification_listeners",
            "${context.packageName}/com.crowleysimon.panel.notifications.ListenerService",
        )
        val notificationManager =
            context.getSystemService(android.app.NotificationManager::class.java)
        org.robolectric.Shadows.shadowOf(notificationManager)
            .setNotificationPolicyAccessGranted(true)

        // `Settings.System.canWrite` is gated by the WRITE_SETTINGS app op,
        // which Robolectric backs with ShadowAppOpsManager.
        org.robolectric.Shadows.shadowOf(
            context.getSystemService(android.app.AppOpsManager::class.java),
        ).setMode(
            android.app.AppOpsManager.OPSTR_WRITE_SETTINGS,
            android.app.AppOpsManager.MODE_ALLOWED,
            context.packageName,
            -1,
        )
    }
}
