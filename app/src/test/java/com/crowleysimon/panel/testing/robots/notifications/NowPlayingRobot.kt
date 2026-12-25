package com.crowleysimon.panel.testing.robots.notifications

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.input.key.Key
import com.crowleysimon.panel.media.NowPlayingState
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.state.PanelPage
import com.crowleysimon.panel.state.PanelUiState
import com.crowleysimon.panel.testing.robots.ScreenRobot
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.ui.PanelRoot
import com.crowleysimon.panel.ui.nav.AppController
import com.crowleysimon.panel.ui.nav.Navigator
import com.crowleysimon.panel.ui.screens.notifications.NotificationsBody

/** Owns isolated Now Playing content, media hints, and exact transport controls. */
class NowPlayingRobot(harness: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(harness) {

    fun showWithoutNowPlaying() {
        driver.setContent {
            MaterialTheme {
                NotificationsBody(
                    items = emptyList(),
                    selectedIndex = 0,
                    pendingKeys = emptySet(),
                    now = 1_700_000_000_000L,
                    accessGranted = true,
                    onSelectedIndexChange = {},
                    onOpen = {},
                    onDismiss = {},
                    onUndo = {},
                    onRequestAccess = {},
                    nowPlaying = null,
                )
            }
        }
    }

    fun showWithNotification(
        notification: NotificationItem,
        nowPlaying: NowPlayingState,
        onTogglePlayPause: () -> Unit,
        onSkipBack: () -> Unit,
        onSkipForward: () -> Unit,
        onOpenPlayer: () -> Unit,
    ) {
        driver.setContent {
            MaterialTheme {
                NotificationsBody(
                    items = listOf(notification),
                    selectedIndex = 0,
                    pendingKeys = emptySet(),
                    now = 1_700_000_000_000L,
                    accessGranted = true,
                    onSelectedIndexChange = {},
                    onOpen = {},
                    onDismiss = {},
                    onUndo = {},
                    onRequestAccess = {},
                    nowPlaying = nowPlaying,
                    onTogglePlayPause = onTogglePlayPause,
                    onSkipBack = onSkipBack,
                    onSkipForward = onSkipForward,
                    onOpenPlayer = onOpenPlayer,
                )
            }
        }
    }

    fun showPanelRoot(
        navigator: Navigator,
        controller: AppController,
        notification: NotificationItem,
        nowPlaying: NowPlayingState,
        onOpenNotification: (NotificationItem) -> Unit,
        onTogglePlayPause: () -> Unit,
        onSkipBack: () -> Unit,
        onSkipForward: () -> Unit,
    ) {
        driver.setContent {
            MaterialTheme {
                PanelRoot(
                    navigator = navigator,
                    controller = controller,
                    panel = PanelUiState(page = PanelPage.NOTIFICATIONS, visible = true),
                    now = 1_700_000_000_000L,
                    notifications = listOf(notification),
                    pendingKeys = emptySet(),
                    accessGranted = true,
                    sections = emptyList(),
                    onOpenNotification = onOpenNotification,
                    onDismissRequest = {},
                    onUndoRequest = {},
                    onRowAction = {},
                    onSetupOutcome = {},
                    onJump = {},
                    onRequestNotificationAccess = {},
                    nowPlaying = nowPlaying,
                    onTogglePlayPause = onTogglePlayPause,
                    onSkipBack = onSkipBack,
                    onSkipForward = onSkipForward,
                    onOpenPlayer = {},
                )
            }
        }
    }

    fun assertHiddenWithEmptyState() {
        assertTagAbsent("now_playing_row")
        assertTextDisplayed("No notifications")
    }

    fun assertAtTopWithNotification(notification: NotificationItem, nowPlaying: NowPlayingState) {
        assertTagDisplayed("now_playing_row")
        assertTextDisplayed("1 ${nowPlaying.title}")
        assertTextDisplayed(checkNotNull(nowPlaying.subtitle))
        assertTextDisplayed("2 ${notification.title}")
    }

    fun pressCenter() = pressedKey(Key.DirectionCenter)
    fun pressLeft() = pressedKey(Key.DirectionLeft)
    fun pressRight() = pressedKey(Key.DirectionRight)
    fun pressDown() = pressedKey(Key.DirectionDown)

    fun clickPlayPause() = clickTag("now_playing_play_pause")
    fun clickBack() = clickTag("now_playing_back")
    fun clickForward() = clickTag("now_playing_forward")
    fun clickOpenPlayer() = clickTag("now_playing_open")

    fun assertMediaHints() {
        assertTextDisplayed("Pause")
        assertTextDisplayed("Back")
        assertTextDisplayed("Forward")
    }

    fun clickMediaHints() {
        clickText("Pause")
        clickText("Back")
        clickText("Forward")
    }

    fun assertNotificationHints() {
        assertTextDisplayed("Open")
        assertTextDisplayed("Dismiss")
    }

    fun clickOpenHint() = clickText("Open")
}
