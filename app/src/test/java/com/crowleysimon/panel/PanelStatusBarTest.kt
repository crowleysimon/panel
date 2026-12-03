package com.crowleysimon.panel

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets as OverriddenWindowInsets
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.state.PanelPage
import com.crowleysimon.panel.state.PanelUiState
import com.crowleysimon.panel.ui.PanelRoot
import com.crowleysimon.panel.ui.nav.AppController
import com.crowleysimon.panel.ui.nav.Navigator
import com.crowleysimon.panel.ui.theme.SettingsTheme
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The panel is edge-to-edge but keeps the status bar visible. Before this test's
 * fix `installImmersiveMode` hid the whole bar and never set the icon appearance,
 * so light screens showed white glyphs on the cream background and the clock
 * ghosted under the header. Now the status bar stays requested visible, its icons
 * turn dark only in light mode, and PanelRoot's safeDrawing top inset keeps the
 * header below the bar.
 *
 * Falsified by hiding the status bar again or by leaving the appearance flag at
 * its default: the light case then reports light glyphs and/or a hidden bar.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(
    application = HiltTestApplication::class,
    sdk = [34],
    qualifiers = "w360dp-h800dp-notnight",
)
class PanelStatusBarTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun theStatusBarFollowsTheThemeAndTheHeaderClearsItsInset() {
        assertTheHeaderClearsAVisibleStatusBar()

        // ThemeMode LIGHT (and SYSTEM resolving light) is a notnight configuration.
        val light = windowPolicy()
        assertTrue(
            "light theme must request dark status-bar glyphs",
            light.lightGlyphs,
        )
        assertTrue(
            "the status bar must stay visible instead of being hidden",
            light.requestedVisible,
        )
        assertTrue(
            "the status bar must be transparent so the light panel canvas shows " +
                "through behind the dark glyphs (was ${light.statusBarColor})",
            light.statusBarColor == Color.TRANSPARENT,
        )

        // ThemeMode DARK (and SYSTEM resolving dark) is a night configuration.
        RuntimeEnvironment.setQualifiers("w360dp-h800dp-night")
        val dark = windowPolicy()
        assertFalse(
            "dark theme must keep light status-bar glyphs",
            dark.lightGlyphs,
        )
        assertTrue(
            "the status bar must stay visible in dark theme too",
            dark.requestedVisible,
        )
        assertTrue(
            "the status bar must match the dark panel canvas instead of the " +
                "theme's opaque colour (was ${dark.statusBarColor})",
            dark.statusBarColor == Color.TRANSPARENT,
        )
    }

    /**
     * A visible status bar inset must push the panel header down. The production
     * root already uses safeDrawing; this pins that the inset is honoured rather
     * than drawn over.
     */
    private fun assertTheHeaderClearsAVisibleStatusBar() {
        val statusBarPx = 96
        val navigator = Navigator()
        composeRule.setContent {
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
        composeRule.waitUntilAtLeastOneExists(hasText(title), timeoutMillis = 5_000)
        val headerTop = composeRule.onAllNodesWithText(title)
            .onFirst()
            .fetchSemanticsNode()
            .boundsInRoot
            .top
        assertTrue(
            "the header must start below the visible status bar: " +
                "top=$headerTop, inset=$statusBarPx",
            headerTop >= statusBarPx,
        )
    }

    private fun windowPolicy(): WindowPolicy {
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

    /**
     * Robolectric windows have no real system bars, so the app's request is read
     * from the controller's requested-visible type mask (it is what the platform
     * would honour): the status-bar bit must be set, not hidden.
     */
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

    private data class WindowPolicy(
        val lightGlyphs: Boolean,
        val requestedVisible: Boolean,
        val statusBarColor: Int,
    )
}
