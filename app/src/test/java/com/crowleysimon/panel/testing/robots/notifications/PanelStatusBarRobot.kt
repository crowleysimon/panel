package com.crowleysimon.panel.testing.robots.notifications

import android.app.Activity
import android.content.Context
import android.view.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets as OverriddenWindowInsets
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.R
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.state.PanelPage
import com.crowleysimon.panel.state.PanelUiState
import com.crowleysimon.panel.testing.robots.ScreenRobot
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.ui.PanelRoot
import com.crowleysimon.panel.ui.nav.AppController
import com.crowleysimon.panel.ui.nav.Navigator
import com.crowleysimon.panel.ui.theme.SettingsTheme
import org.junit.Assert.assertTrue

/** Owns real Android window policy reads and the panel header's status-bar inset assertions. */
class PanelStatusBarRobot(harness: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(harness) {

    /** The production safeDrawing inset must keep the header below the requested visible bar. */
    fun assertTheHeaderClearsAVisibleStatusBar() {
        val statusBarPx = 96
        val navigator = Navigator()
        driver.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.OverriddenWindowInsets(
                    WindowInsetsCompat.Builder()
                        .setInsets(
                            WindowInsetsCompat.Type.statusBars(),
                            Insets.of(0, statusBarPx, 0, 0),
                        )
                        .build(),
                ),
            ) {
                SettingsTheme(darkTheme = false) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        PanelRoot(
                            navigator = navigator,
                            controller = AppController(navigator) { /* no flip in this test */ },
                            panel = PanelUiState(page = PanelPage.NOTIFICATIONS, visible = true),
                            now = 1_700_000_000_000L,
                            notifications = emptyList(),
                            pendingKeys = emptySet(),
                            accessGranted = true,
                            sections = emptyList(),
                            onOpenNotification = {},
                            onDismissRequest = {},
                            onUndoRequest = {},
                            onRowAction = {},
                            onSetupOutcome = {},
                            onJump = {},
                            onRequestNotificationAccess = {},
                        )
                    }
                }
            }
        }

        val title = context().getString(R.string.title_notifications)
        val headerTop = driver.withCompose {
            waitUntilAtLeastOneExists(hasText(title), timeoutMillis = 5_000)
            onAllNodesWithText(title)
                .onFirst()
                .fetchSemanticsNode()
                .boundsInRoot
                .top
        }
        assertTrue(
            "the header must start below the visible status bar: " +
                "top=$headerTop, inset=$statusBarPx",
            headerTop >= statusBarPx,
        )
    }

    fun windowPolicy(): WindowPolicy {
        val scenario = ActivityScenario.launch(PanelActivity::class.java)
        try {
            var policy: WindowPolicy? = null
            scenario.onActivity { activity ->
                policy = WindowPolicy(
                    lightGlyphs = WindowInsetsControllerCompat(
                        activity.window,
                        activity.window.decorView,
                    ).isAppearanceLightStatusBars,
                    requestedVisible = statusBarRequestedVisible(activity),
                    statusBarColor = activity.window.statusBarColor,
                )
            }
            return checkNotNull(policy) { "the panel activity never reached RESUMED" }
        } finally {
            scenario.close()
        }
    }

    /** Robolectric exposes the platform's requested-visible type mask through this field. */
    private fun statusBarRequestedVisible(activity: Activity): Boolean {
        val controller = activity.window.decorView.windowInsetsController
            ?: error("the panel window has no insets controller")
        val requestedVisible = controller.javaClass
            .getDeclaredField("mRequestedVisibleTypes")
            .apply { isAccessible = true }
            .getInt(controller)
        return (requestedVisible and WindowInsets.Type.statusBars()) != 0
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    data class WindowPolicy(
        val lightGlyphs: Boolean,
        val requestedVisible: Boolean,
        val statusBarColor: Int,
    )
}
