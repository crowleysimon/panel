package com.crowleysimon.panel.testing.robots.screen

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets as OverriddenWindowInsets
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.state.PanelPage
import com.crowleysimon.panel.state.PanelUiState
import com.crowleysimon.panel.testing.robots.ScreenRobot
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.ui.PanelRoot
import com.crowleysimon.panel.ui.nav.AppController
import com.crowleysimon.panel.ui.nav.Navigator
import com.crowleysimon.panel.ui.theme.SettingsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals

class PanelHintBarRobot(harness: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(harness) {
    fun show(navigator: Navigator, item: NotificationItem, navBarPx: Int) {
        driver.setContent {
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
    }

    fun assertColourExtendsThrough(navBarPx: Int) {
        val pixels = driver.withCompose { onRoot().captureToImage() }.toPixelMap()
        val centre = pixels.width / 2
        val bottom = pixels[centre, pixels.height - 2]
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
