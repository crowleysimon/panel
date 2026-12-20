package com.crowleysimon.panel

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.media.MediaSessionSource
import com.crowleysimon.panel.media.NowPlayingState
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.testing.FakeMediaSessionSource
import com.crowleysimon.panel.testing.assertConsumed
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.dispatchKey
import com.crowleysimon.panel.testing.holdHardwareKey
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.pressHardwareKey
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
    val composeRule = createAndroidComposeRule<PanelActivity>()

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

    private fun string(id: Int): String = context().getString(id)

    private fun pressBack() {
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun leaveSetupAndGrantAccess() {
        pressBack()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(string(R.string.notifications_no_access))
                .fetchSemanticsNodes().isNotEmpty()
        }
        Settings.Secure.putString(
            context().contentResolver,
            "enabled_notification_listeners",
            "${context().packageName}/$INTERCEPTOR_CLASS",
        )
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(string(R.string.notifications_empty))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        composeRule.waitForIdle()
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

    private fun intentFor(title: String): PendingIntent = PendingIntent.getActivity(
        context(),
        title.hashCode(),
        Intent("com.crowleysimon.panel.PROBE", Uri.parse("panel-probe://$title")),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun nextActivityIntent(): Intent? {
        var started: Intent? = null
        composeRule.runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    @Test
    fun activityLifecycleStartsRefreshesAndStopsMediaSessionSource() {
        val startsBefore = source.started
        val refreshesBefore = source.refreshes
        val stopsBefore = source.stopped
        assertTrue("onStart must start media session observation", startsBefore >= 1)
        assertTrue("onResume must refresh media session state", refreshesBefore >= 1)

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.waitForIdle()
        assertTrue("onStop must stop media session observation", source.stopped > stopsBefore)

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertTrue("re-entering onStart must start observation again", source.started > startsBefore)
        assertTrue("re-entering onResume must refresh again", source.refreshes > refreshesBefore)
    }

    @Test
    fun nowPlayingRowAppearsAboveEmptyStateAndRespondsToHardwareKeys() {
        leaveSetupAndGrantAccess()
        composeRule.onNodeWithText(string(R.string.notifications_empty)).assertIsDisplayed()

        source.emit(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = TRACK_SUBTITLE,
                isPlaying = true,
                packageName = PLAYER_PKG,
            ),
        )
        composeRule.awaitListFocus("now_playing_row")

        composeRule.onNodeWithText(string(R.string.notifications_empty)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.now_playing_label)).assertIsDisplayed()
        composeRule.onNodeWithText("1 $TRACK_TITLE").assertIsDisplayed()
        composeRule.onNodeWithText(TRACK_SUBTITLE).assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(1, source.playPauseToggles)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(1, source.skipBacks)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(1, source.skipForwards)

        var starConsumed = false
        composeRule.runOnUiThread {
            starConsumed = composeRule.activity.dispatchKey(KeyEvent.KEYCODE_STAR)
        }
        composeRule.waitForIdle()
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
        composeRule.awaitListFocus("now_playing_row")

        composeRule.holdHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER, repeats = 3)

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
        composeRule.awaitListFocus("now_playing_row")
        seed(item("a", ALPHA))
        composeRule.onNodeWithTag("now_playing_row").assertIsSelected()

        // Playing state advertises Pause + Back + Forward + Open (*).
        composeRule.onNodeWithText(string(R.string.now_playing_pause)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.now_playing_skip_back)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.now_playing_skip_forward)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.hint_open)).assertIsDisplayed()

        // Paused state switches the OK hint from Pause to Play.
        source.emit(
            NowPlayingState(
                title = TRACK_TITLE,
                subtitle = TRACK_SUBTITLE,
                isPlaying = false,
                packageName = PLAYER_PKG,
            ),
        )
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(string(R.string.now_playing_play))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(string(R.string.now_playing_play)).assertIsDisplayed()

        // Moving down to the notification row restores notification hints and clears the * override.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("notif_a").assertIsSelected()
        composeRule.onNodeWithText(string(R.string.now_playing_play)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.hint_dismiss)).assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_STAR)
        assertEquals("Star must not open player when focused on a notification", 0, source.opens)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(setOf("a"), repository.pendingDismissals.value)
        assertEquals("Left on a notification must dismiss, not skip back", 0, source.skipBacks)
    }

    @Test
    fun nowPlayingArrivingAtTopKeepsFocusOnCurrentNotificationAndStoppingClampsToFirst() {
        leaveSetupAndGrantAccess()
        seed(item("a", ALPHA), item("b", BETA))
        composeRule.awaitListFocus("notif_a")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("notif_b").assertIsSelected()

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
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(string(R.string.now_playing_label))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("now_playing_row").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_b").assertIsSelected()

        // Move up to Now Playing, then stop the session: selection clamps cleanly to Alpha.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_UP)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_UP)
        composeRule.onNodeWithTag("now_playing_row").assertIsSelected()

        source.emit(null)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(string(R.string.now_playing_label))
                .fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("notif_a").assertIsSelected()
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
        composeRule.awaitListFocus("now_playing_row")
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        composeRule.onNodeWithTag("now_playing_row").assertIsSelected()

        // Digit 2 selects and opens the first notification (shifted below Now Playing).
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_2)
        composeRule.onNodeWithTag("notif_a").assertIsSelected()
        assertEquals(Uri.parse("panel-probe://$ALPHA"), nextActivityIntent()?.data)
        assertEquals(0, source.playPauseToggles)

        // Digit 1 selects Now Playing and toggles play/pause.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_1)
        composeRule.onNodeWithTag("now_playing_row").assertIsSelected()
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
        composeRule.awaitListFocus("now_playing_row")

        composeRule.onNodeWithTag("now_playing_back").performClick()
        composeRule.onNodeWithTag("now_playing_play_pause").performClick()
        composeRule.onNodeWithTag("now_playing_forward").performClick()
        composeRule.onNodeWithTag("now_playing_open").performClick()
        composeRule.waitForIdle()

        assertEquals(1, source.skipBacks)
        assertEquals(1, source.playPauseToggles)
        assertEquals(1, source.skipForwards)
        assertEquals(1, source.opens)
    }

    private companion object {
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
        const val APP_NAME = "ProbeApp"
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val TRACK_TITLE = "Episode 42"
        const val TRACK_SUBTITLE = "Radio Show"
        const val PLAYER_PKG = "com.crowleysimon.podcast"
    }
}
