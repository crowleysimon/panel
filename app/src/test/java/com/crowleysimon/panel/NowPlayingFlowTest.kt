package com.crowleysimon.panel

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.media.MediaSessionSource
import com.crowleysimon.panel.media.NowPlayingState
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.testing.FakeMediaSessionSource
import com.crowleysimon.panel.testing.assertConsumed
import com.crowleysimon.panel.testing.robots.NotificationsRobot
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.SetupRobot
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

    private val setup = SetupRobot(panel)
    private val notifications = NotificationsRobot(panel)

    @Inject
    lateinit var mediaSessionSource: MediaSessionSource

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var clock: Clock

    private val source: FakeMediaSessionSource
        get() = mediaSessionSource as FakeMediaSessionSource

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun leaveSetupAndGrantAccess() {
        setup.leaveSetup()
        notifications.grantListenerAccess()
        notifications.awaitEmptyState()
    }

    private fun item(
        key: String,
        title: String,
        contentIntent: PendingIntent? = null,
    ) = NotificationItem(
        key = key,
        appName = APP_NAME,
        icon = null,
        title = title,
        body = "body of $title",
        postTime = clock.millis(),
        contentIntent = contentIntent,
    )

    private fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        panel.waitForIdle()
    }

    private fun intentFor(title: String): PendingIntent = PendingIntent.getActivity(
        context(),
        title.hashCode(),
        Intent("com.crowleysimon.panel.PROBE", Uri.parse("panel-probe://$title")),
        PendingIntent.FLAG_IMMUTABLE,
    )

    @Test
    fun activityLifecycleStartsRefreshesAndStopsMediaSessionSource() {
        val startsBefore = source.started
        val refreshesBefore = source.refreshes
        val stopsBefore = source.stopped
        assertTrue("onStart must start media session observation", startsBefore >= 1)
        assertTrue("onResume must refresh media session state", refreshesBefore >= 1)

        panel.moveTo(Lifecycle.State.CREATED)
        panel.waitForIdle()
        assertTrue("onStop must stop media session observation", source.stopped > stopsBefore)

        panel.moveTo(Lifecycle.State.RESUMED)
        panel.waitForIdle()
        assertTrue("re-entering onStart must start observation again", source.started > startsBefore)
        assertTrue("re-entering onResume must refresh again", source.refreshes > refreshesBefore)
    }

    @Test
    fun nowPlayingRowAppearsAboveEmptyStateAndRespondsToHardwareKeys() {
        leaveSetupAndGrantAccess()
        notifications.assertEmptyStateDisplayed()

        source.emit(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = TRACK_SUBTITLE,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        notifications.awaitNowPlayingFocus()

        notifications.assertEmptyStateAbsent()
        notifications.assertNowPlayingDetails(TRACK_TITLE, TRACK_SUBTITLE)

        notifications.confirmFocused()
        assertEquals(1, source.playPauseToggles)

        notifications.dismissFocused()
        assertEquals(1, source.skipBacks)

        notifications.undoFocused()
        assertEquals(1, source.skipForwards)

        val starConsumed = panel.dispatchKey(KeyEvent.KEYCODE_STAR)
        assertConsumed(starConsumed, "Star key on focused Now Playing row")
        assertEquals(1, source.opens)
    }

    @Test
    fun heldCenterKeyOnNowPlayingTogglesPlayPauseOnce() {
        leaveSetupAndGrantAccess()
        source.emit(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = null,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        notifications.awaitNowPlayingFocus()

        notifications.holdConfirmFocused(repeats = 3)

        assertEquals(
            "a held centre press on Now Playing must toggle play/pause only once",
            1,
            source.playPauseToggles,
        )
    }

    @Test
    fun movingFocusToNotificationDeactivatesStarOverrideAndSwitchesHints() {
        leaveSetupAndGrantAccess()
        source.emit(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = TRACK_SUBTITLE,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        notifications.awaitNowPlayingFocus()
        seed(item("a", ALPHA))
        notifications.assertNowPlayingSelected()

        // Playing state advertises Pause + Back + Forward + Open (*).
        notifications.assertPlayingHintsDisplayed()

        // Paused state switches the OK hint from Pause to Play.
        source.emit(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = TRACK_SUBTITLE,
                isPlaying = false,
                packageName = PLAYER_PKG,
            ),
        )
        notifications.awaitPlayHint()
        notifications.assertPlayHintDisplayed()

        // Moving down to the notification row restores notification hints and clears the * override.
        notifications.selectNext()
        notifications.assertNotificationSelected("a")
        notifications.assertPlayHintAbsent()
        notifications.assertDismissHintDisplayed()

        panel.pressKey(KeyEvent.KEYCODE_STAR)
        assertEquals("Star must not open player when focused on a notification", 0, source.opens)

        notifications.dismissFocused()
        assertEquals(setOf("a"), repository.pendingDismissals.value)
        assertEquals("Left on a notification must dismiss, not skip back", 0, source.skipBacks)
    }

    @Test
    fun nowPlayingArrivingAtTopKeepsFocusOnCurrentNotificationAndStoppingClampsToFirst() {
        leaveSetupAndGrantAccess()
        seed(item("a", ALPHA), item("b", BETA))
        notifications.awaitNotificationFocus("a")
        notifications.selectNext()
        notifications.assertNotificationSelected("b")

        // Media starts playing while the user is focused on Beta; stable key tracking
        // must keep the focus ring on Beta instead of sliding onto Alpha.
        source.emit(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = null,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        notifications.awaitNowPlayingArrival()
        notifications.assertNowPlayingDisplayed()
        notifications.assertNotificationSelected("b")

        // Move up to Now Playing, then stop the session: selection clamps cleanly to Alpha.
        notifications.selectPrevious()
        notifications.selectPrevious()
        notifications.assertNowPlayingSelected()

        source.emit(null)
        notifications.awaitNowPlayingRemoval()
        notifications.assertNotificationSelected("a")
    }

    @Test
    fun digitShortcutsControlNowPlayingAndNotificationsByPosition() {
        leaveSetupAndGrantAccess()
        source.emit(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = null,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        notifications.awaitNowPlayingFocus()
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        notifications.assertNowPlayingSelected()

        // Digit 2 selects and opens the first notification (shifted below Now Playing).
        notifications.selectDigit(2)
        notifications.assertNotificationSelected("a")
        assertEquals(Uri.parse("panel-probe://$ALPHA"), panel.nextAppIntent()?.data)
        assertEquals(0, source.playPauseToggles)

        // Digit 1 selects Now Playing and toggles play/pause.
        notifications.selectDigit(1)
        notifications.assertNowPlayingSelected()
        assertEquals(1, source.playPauseToggles)
    }

    @Test
    fun touchButtonsOnNowPlayingRowDispatchToController() {
        leaveSetupAndGrantAccess()
        source.emit(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = TRACK_SUBTITLE,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        notifications.awaitNowPlayingFocus()

        notifications.clickBackTransport()
        notifications.clickPlayPauseTransport()
        notifications.clickForwardTransport()
        notifications.clickOpenPlayer()
        panel.waitForIdle()

        assertEquals(1, source.skipBacks)
        assertEquals(1, source.playPauseToggles)
        assertEquals(1, source.skipForwards)
        assertEquals(1, source.opens)
    }

    private companion object {
        const val APP_NAME = "ProbeApp"
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val TRACK_TITLE = "Episode 42"
        const val TRACK_SUBTITLE = "Radio Show"
        const val PLAYER_PKG = "com.crowleysimon.podcast"
    }
}
