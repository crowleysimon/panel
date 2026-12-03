package com.crowleysimon.panel.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets as OverriddenWindowInsets
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.R
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.state.PanelPage
import com.crowleysimon.panel.state.PanelUiState
import com.crowleysimon.panel.ui.nav.AppController
import com.crowleysimon.panel.ui.nav.Navigator
import com.crowleysimon.panel.ui.theme.SettingsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Edge-to-edge defect: the hint bar's rounded box sat above the navigation-bar
 * inset and the screen background showed through the strip below it. The root
 * now leaves the bottom inset to the hint bar, whose background owns it, so its
 * colour reaches the bottom of the screen.
 *
 * Falsified by padding the root's bottom again (or dropping the bar's inset
 * padding): the bottom row then renders the screen background and the colour
 * comparison fails.
 *
 * The insets are injected with `DeviceConfigurationOverride.WindowInsets`
 * because Robolectric windows have no system bars; the assertion samples the
 * real rendering, so it needs native graphics.
 *
 * Harness (a): the real root (`PanelRoot`) with plain arguments — the initial
 * Panel screen needs no Hilt. The Activity's Surface wrapper is reproduced so
 * the sampled screen colour is the production one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HintBarEdgeToEdgeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun str(id: Int): String = context().getString(id)

    @Test
    fun theHintBarBackgroundReachesTheBottomOfTheScreen() {
        val navBarPx = 96
        val navigator = Navigator()
        val item = NotificationItem(
            key = "a",
            appName = "TestApp",
            icon = null,
            title = "Alpha",
            body = "body-a",
            postTime = 1_700_000_000_000L,
        )
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.OverriddenWindowInsets(
                    WindowInsetsCompat.Builder()
                        .setInsets(
                            WindowInsetsCompat.Type.navigationBars(),
                            Insets.of(0, 0, 0, navBarPx),
                        )
                        .build(),
                ),
            ) {
                SettingsTheme {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        PanelRoot(
                            navigator = navigator,
                            controller = AppController(navigator) { /* no flip in this test */ },
                            panel = PanelUiState(page = PanelPage.NOTIFICATIONS, visible = true),
                            now = 1_700_000_000_000L,
                            notifications = listOf(item),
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
        composeRule.waitUntilAtLeastOneExists(
            hasText(str(R.string.key_call)),
            timeoutMillis = 5_000,
        )

        val pixels = composeRule.onRoot().captureToImage().toPixelMap()
        val centre = pixels.width / 2
        val bottom = pixels[centre, pixels.height - 2]
        // Inset above the bottom edge: inside the hint bar whether or not the
        // bar covers the navigation-bar strip (its text sits above it either
        // way), so this is the bar's own colour.
        val insideTheHintBar = pixels[centre, pixels.height - navBarPx - 2]
        val screenBackground = pixels[pixels.width - 2, 2]

        assertNotEquals(
            "the screen background must be visible somewhere other than the bar",
            screenBackground,
            insideTheHintBar,
        )
        assertEquals(
            "the hint bar's colour must extend down to the bottom of the screen",
            insideTheHintBar,
            bottom,
        )
    }
}
