package com.crowleysimon.panel

import android.net.Uri
import android.view.KeyEvent
import androidx.lifecycle.Lifecycle
import com.crowleysimon.panel.media.MediaSessionSource
import com.crowleysimon.panel.media.NowPlayingState
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.testing.FakeMediaSessionSource
import com.crowleysimon.panel.testing.assertConsumed
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.notifications.NowPlayingFlowRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Clock
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end Now Playing media session flows on the real [PanelActivity] + Hilt graph:
 * lifecycle start/refresh/stop wiring, hardware key transport controls and held-key
 * repeat guard, `*` key override scoping to the focused Now Playing row, dynamic
 * HintBar switching, stable notification focus when media arrives or stops, digit
 * shortcuts, and touch control buttons.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class NowPlayingFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val panel = PanelActivityRobot()

    @Inject
    lateinit var mediaSessionSource: MediaSessionSource

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var clock: Clock

    private val source: FakeMediaSessionSource
        get() = mediaSessionSource as FakeMediaSessionSource

    private lateinit var nowPlaying: NowPlayingFlowRobot

    @Before
    fun setUp() {
        hiltRule.inject()
        nowPlaying = NowPlayingFlowRobot(panel, source, repository, clock)
    }

    @Test
    fun activityLifecycleStartsRefreshesAndStopsMediaSessionSource() {
        val startsBefore = source.started
        val refreshesBefore = source.refreshes
        val stopsBefore = source.stopped
        assertTrue("onStart must start media session observation", startsBefore >= 1)
        assertTrue("onResume must refresh media session state", refreshesBefore >= 1)

        nowPlaying.moveActivityTo(Lifecycle.State.CREATED)
        assertTrue("onStop must stop media session observation", source.stopped > stopsBefore)

        nowPlaying.moveActivityTo(Lifecycle.State.RESUMED)
        assertTrue("re-entering onStart must start observation again", source.started > startsBefore)
        assertTrue("re-entering onResume must refresh again", source.refreshes > refreshesBefore)
    }

    @Test
    fun nowPlayingRowAppearsAboveEmptyStateAndRespondsToHardwareKeys() {
        nowPlaying.leaveSetupAndGrantAccess()
        nowPlaying.assertEmptyStateDisplayed()

        nowPlaying.emitNowPlaying(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = TRACK_SUBTITLE,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        nowPlaying.awaitNowPlayingFocus()

        nowPlaying.assertEmptyStateAbsent()
        nowPlaying.assertNowPlayingDetails(TRACK_TITLE, TRACK_SUBTITLE)

        nowPlaying.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(1, source.playPauseToggles)

        nowPlaying.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(1, source.skipBacks)

        nowPlaying.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(1, source.skipForwards)

        val starConsumed = nowPlaying.dispatchPanelKey(KeyEvent.KEYCODE_STAR)
        assertConsumed(starConsumed, "Star key on focused Now Playing row")
        assertEquals(1, source.opens)
    }

    @Test
    fun heldCenterKeyOnNowPlayingTogglesPlayPauseOnce() {
        nowPlaying.leaveSetupAndGrantAccess()
        nowPlaying.emitNowPlaying(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = null,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        nowPlaying.awaitNowPlayingFocus()

        nowPlaying.holdHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER, repeats = 3)

        assertEquals(
            "a held centre press on Now Playing must toggle play/pause only once",
            1,
            source.playPauseToggles,
        )
    }

    @Test
    fun movingFocusToNotificationDeactivatesStarOverrideAndSwitchesHints() {
        nowPlaying.leaveSetupAndGrantAccess()
        nowPlaying.emitNowPlaying(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = TRACK_SUBTITLE,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        nowPlaying.awaitNowPlayingFocus()
        nowPlaying.seed("a" to ALPHA)
        nowPlaying.assertNowPlayingSelected()

        // Playing state advertises Pause + Back + Forward + Open (*).
        nowPlaying.assertPlayingHints()

        // Paused state switches the OK hint from Pause to Play.
        nowPlaying.emitNowPlaying(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = TRACK_SUBTITLE,
                isPlaying = false,
                packageName = PLAYER_PKG,
            ),
        )
        nowPlaying.awaitPlayHint()
        nowPlaying.assertPlayHintDisplayed()

        // Moving down to the notification row restores notification hints and clears the * override.
        nowPlaying.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        nowPlaying.assertNotificationSelected("a")
        nowPlaying.assertPlayHintAbsent()
        nowPlaying.assertDismissHintDisplayed()

        nowPlaying.pressHardwareKey(KeyEvent.KEYCODE_STAR)
        assertEquals("Star must not open player when focused on a notification", 0, source.opens)

        nowPlaying.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(setOf("a"), repository.pendingDismissals.value)
        assertEquals("Left on a notification must dismiss, not skip back", 0, source.skipBacks)
    }

    @Test
    fun nowPlayingArrivingAtTopKeepsFocusOnCurrentNotificationAndStoppingClampsToFirst() {
        nowPlaying.leaveSetupAndGrantAccess()
        nowPlaying.seed("a" to ALPHA, "b" to BETA)
        nowPlaying.awaitNotificationFocus("a")
        nowPlaying.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        nowPlaying.assertNotificationSelected("b")

        // Media starts playing while the user is focused on Beta; stable key tracking
        // must keep the focus ring on Beta instead of sliding onto Alpha.
        nowPlaying.emitNowPlaying(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = null,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        nowPlaying.awaitNowPlayingArrival()
        nowPlaying.assertNowPlayingDisplayed()
        nowPlaying.assertNotificationSelected("b")

        // Move up to Now Playing, then stop the session: selection clamps cleanly to Alpha.
        nowPlaying.pressHardwareKey(KeyEvent.KEYCODE_DPAD_UP)
        nowPlaying.pressHardwareKey(KeyEvent.KEYCODE_DPAD_UP)
        nowPlaying.assertNowPlayingSelected()

        nowPlaying.emitNowPlaying(null)
        nowPlaying.awaitNowPlayingRemoval()
        nowPlaying.assertNotificationSelected("a")
    }

    @Test
    fun digitShortcutsControlNowPlayingAndNotificationsByPosition() {
        nowPlaying.leaveSetupAndGrantAccess()
        nowPlaying.emitNowPlaying(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = null,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        nowPlaying.awaitNowPlayingFocus()
        nowPlaying.seedWithContentIntent("a", ALPHA)
        nowPlaying.assertNowPlayingSelected()

        // Digit 2 selects and opens the first notification (shifted below Now Playing).
        nowPlaying.pressHardwareKey(KeyEvent.KEYCODE_2)
        nowPlaying.assertNotificationSelected("a")
        assertEquals(Uri.parse("panel-probe://$ALPHA"), nowPlaying.nextActivityIntent()?.data)
        assertEquals(0, source.playPauseToggles)

        // Digit 1 selects Now Playing and toggles play/pause.
        nowPlaying.pressHardwareKey(KeyEvent.KEYCODE_1)
        nowPlaying.assertNowPlayingSelected()
        assertEquals(1, source.playPauseToggles)
    }

    @Test
    fun touchButtonsOnNowPlayingRowDispatchToController() {
        nowPlaying.leaveSetupAndGrantAccess()
        nowPlaying.emitNowPlaying(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = TRACK_SUBTITLE,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        nowPlaying.awaitNowPlayingFocus()

        nowPlaying.clickBack()
        nowPlaying.clickPlayPause()
        nowPlaying.clickForward()
        nowPlaying.clickOpenPlayer()
        nowPlaying.waitForIdle()

        assertEquals(1, source.skipBacks)
        assertEquals(1, source.playPauseToggles)
        assertEquals(1, source.skipForwards)
        assertEquals(1, source.opens)
    }

    private companion object {
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val TRACK_TITLE = "Episode 42"
        const val TRACK_SUBTITLE = "Radio Show"
        const val PLAYER_PKG = "com.crowleysimon.podcast"
    }
}
