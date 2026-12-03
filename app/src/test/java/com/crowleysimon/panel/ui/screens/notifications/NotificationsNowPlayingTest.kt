package com.crowleysimon.panel.ui.screens.notifications

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.panel.media.NowPlayingState
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.state.PanelPage
import com.crowleysimon.panel.state.PanelUiState
import com.crowleysimon.panel.ui.PanelRoot
import com.crowleysimon.panel.ui.nav.AppController
import com.crowleysimon.panel.ui.nav.Navigator
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationsNowPlayingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val samplePlaying = NowPlayingState(
        title = "Episode 42: Space",
        subtitle = "Science Daily",
        isPlaying = true,
        packageName = "com.crowleysimon.podcasts",
    )

    private val sampleNotif = NotificationItem(
        key = "n1",
        appName = "Mail",
        icon = null,
        title = "Hello",
        body = "Message body",
        postTime = 1_700_000_000_000L,
    )

    @Test
    fun hiddenCompletelyWhenNowPlayingIsNull() {
        composeRule.setContent {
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
        composeRule.onNodeWithTag("now_playing_row").assertDoesNotExist()
        composeRule.onNodeWithText("No notifications").assertIsDisplayed()
    }

    @Test
    fun rendersAtTopAndHandlesDpadAndTouchControls() {
        var playPauseCount = 0
        var backCount = 0
        var forwardCount = 0
        var openCount = 0

        composeRule.setContent {
            MaterialTheme {
                NotificationsBody(
                    items = listOf(sampleNotif),
                    selectedIndex = 0,
                    pendingKeys = emptySet(),
                    now = 1_700_000_000_000L,
                    accessGranted = true,
                    onSelectedIndexChange = {},
                    onOpen = {},
                    onDismiss = {},
                    onUndo = {},
                    onRequestAccess = {},
                    nowPlaying = samplePlaying,
                    onTogglePlayPause = { playPauseCount++ },
                    onSkipBack = { backCount++ },
                    onSkipForward = { forwardCount++ },
                    onOpenPlayer = { openCount++ },
                )
            }
        }

        composeRule.onNodeWithTag("now_playing_row").assertIsDisplayed()
        composeRule.onNodeWithText("1 Episode 42: Space").assertIsDisplayed()
        composeRule.onNodeWithText("Science Daily").assertIsDisplayed()
        composeRule.onNodeWithText("2 Hello").assertIsDisplayed()

        // D-pad actions on Now Playing row
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        assertEquals(1, playPauseCount)
        assertEquals(1, backCount)
        assertEquals(1, forwardCount)

        // Touch controls on Now Playing row
        composeRule.onNodeWithTag("now_playing_play_pause").performClick()
        composeRule.onNodeWithTag("now_playing_back").performClick()
        composeRule.onNodeWithTag("now_playing_forward").performClick()
        composeRule.onNodeWithTag("now_playing_open").performClick()
        assertEquals(2, playPauseCount)
        assertEquals(2, backCount)
        assertEquals(2, forwardCount)
        assertEquals(1, openCount)
    }

    @Test
    fun panelRootHintsSwitchBetweenNowPlayingAndNotification() {
        var playPauseCount = 0
        var backCount = 0
        var forwardCount = 0
        val opened = mutableListOf<String>()
        val navigator = Navigator()
        val controller = AppController(navigator) {}

        composeRule.setContent {
            MaterialTheme {
                PanelRoot(
                    navigator = navigator,
                    controller = controller,
                    panel = PanelUiState(page = PanelPage.NOTIFICATIONS, visible = true),
                    now = 1_700_000_000_000L,
                    notifications = listOf(sampleNotif),
                    pendingKeys = emptySet(),
                    accessGranted = true,
                    sections = emptyList(),
                    onOpenNotification = { opened += it.key },
                    onDismissRequest = {},
                    onUndoRequest = {},
                    onRowAction = {},
                    onSetupOutcome = {},
                    onJump = {},
                    onRequestNotificationAccess = {},
                    nowPlaying = samplePlaying,
                    onTogglePlayPause = { playPauseCount++ },
                    onSkipBack = { backCount++ },
                    onSkipForward = { forwardCount++ },
                    onOpenPlayer = {},
                )
            }
        }

        // Focused on Now Playing (index 0): Pause / Back / Forward hints
        composeRule.onNodeWithText("Pause").assertIsDisplayed()
        composeRule.onNodeWithText("Back").assertIsDisplayed()
        composeRule.onNodeWithText("Forward").assertIsDisplayed()
        composeRule.onNodeWithText("Pause").performClick()
        composeRule.onNodeWithText("Back").performClick()
        composeRule.onNodeWithText("Forward").performClick()
        assertEquals(1, playPauseCount)
        assertEquals(1, backCount)
        assertEquals(1, forwardCount)

        // Move down to the notification (index 1): Open / Dismiss hints
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithText("Open").assertIsDisplayed()
        composeRule.onNodeWithText("Dismiss").assertIsDisplayed()
        composeRule.onNodeWithText("Open").performClick()
        assertEquals(listOf("n1"), opened)
    }
}
