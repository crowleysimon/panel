package com.crowleysimon.panel.ui.screens.notifications

import com.crowleysimon.panel.media.NowPlayingState
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.testing.robots.notifications.NowPlayingRobot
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
    val screen = ScreenTestHarness()

    private val nowPlayingRobot = NowPlayingRobot(screen)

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
        nowPlayingRobot.showWithoutNowPlaying()
        nowPlayingRobot.assertHiddenWithEmptyState()
    }

    @Test
    fun rendersAtTopAndHandlesDpadAndTouchControls() {
        var playPauseCount = 0
        var backCount = 0
        var forwardCount = 0
        var openCount = 0

        nowPlayingRobot.showWithNotification(
            notification = sampleNotif,
            nowPlaying = samplePlaying,
            onTogglePlayPause = { playPauseCount++ },
            onSkipBack = { backCount++ },
            onSkipForward = { forwardCount++ },
            onOpenPlayer = { openCount++ },
        )

        nowPlayingRobot.assertAtTopWithNotification(sampleNotif, samplePlaying)

        // D-pad actions on Now Playing row
        nowPlayingRobot.pressCenter()
        nowPlayingRobot.pressLeft()
        nowPlayingRobot.pressRight()
        assertEquals(1, playPauseCount)
        assertEquals(1, backCount)
        assertEquals(1, forwardCount)

        // Touch controls on Now Playing row
        nowPlayingRobot.clickPlayPause()
        nowPlayingRobot.clickBack()
        nowPlayingRobot.clickForward()
        nowPlayingRobot.clickOpenPlayer()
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

        nowPlayingRobot.showPanelRoot(
            navigator = navigator,
            controller = controller,
            notification = sampleNotif,
            nowPlaying = samplePlaying,
            onOpenNotification = { opened += it.key },
            onTogglePlayPause = { playPauseCount++ },
            onSkipBack = { backCount++ },
            onSkipForward = { forwardCount++ },
        )

        // Focused on Now Playing (index 0): Pause / Back / Forward hints
        nowPlayingRobot.assertMediaHints()
        nowPlayingRobot.clickMediaHints()
        assertEquals(1, playPauseCount)
        assertEquals(1, backCount)
        assertEquals(1, forwardCount)

        // Move down to the notification (index 1): Open / Dismiss hints
        nowPlayingRobot.pressDown()
        nowPlayingRobot.assertNotificationHints()
        nowPlayingRobot.clickOpenHint()
        assertEquals(listOf("n1"), opened)
    }
}
