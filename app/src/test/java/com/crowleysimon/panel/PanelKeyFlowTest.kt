package com.crowleysimon.panel

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.panel.OPEN_CHECK_DELAY_MS
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.DndOps
import com.crowleysimon.panel.settings.HintBarStyle
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.SystemSettingsOps
import com.crowleysimon.panel.settings.ThemeMode
import com.crowleysimon.panel.testing.FakeDndOps
import com.crowleysimon.panel.testing.FakeSystemSettingsOps
import com.crowleysimon.panel.testing.assertConsumed
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.dispatchKey
import com.crowleysimon.panel.testing.holdHardwareKey
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.nextStartedIntent
import com.crowleysimon.panel.testing.pressHardwareKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.text.SimpleDateFormat
import java.time.Clock
import java.time.Duration
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/**
 * Tier 4 for the panel body: the real Activity on the real Hilt graph, keys
 * delivered as hardware events to the real `dispatchKeyEvent`, and the result read
 * back out of the real repository, the real controller and the real DataStore.
 * The only fakes are the platform ops the graph binds on purpose
 * ([FakeSystemSettingsOps]) — those *are* the platform boundary, so asserting on
 * them proves the write escaped the UI rather than proving a UI local.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class PanelKeyFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var systemSettings: SystemSettingsOps

    @Inject
    lateinit var dndOps: DndOps

    @Inject
    lateinit var clock: Clock

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    // --- Notifications page -------------------------------------------------------------------

    @Test
    fun withoutListenerAccessOkOpensTheGrantFromTheNumberedRow() {
        leaveSetup()
        composeRule.onNodeWithText(string(R.string.notifications_no_access)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.notifications_empty)).assertDoesNotExist()
        composeRule.onNodeWithText("1 Notification access").assertIsDisplayed()
        composeRule.awaitListFocus("notifications_access_row")
        composeRule.onNodeWithTag("notifications_access_row").assertIsSelected()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, nextAppIntent()?.action)
    }

    @Test
    fun theHeaderShowsTheTimeFromTheClockOnTheGraph() {
        leaveSetup()
        // v2 removes the redundant HH:mm clock subtitle from ScreenHeader.
        val clockTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(clock.millis()))
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText(clockTime, substring = true).assertCountEquals(0)
    }

    @Test
    fun notificationRowsResolveTheirRelativeTimeThroughResources() {
        leaveSetup()
        grantListenerAccess()
        val now = clock.millis()
        seed(
            item("min", "Minutes", postTime = now - 5 * 60_000L),
            item("hr", "Hours", postTime = now - 3 * 3_600_000L),
            item("day", "Days", postTime = now - 2 * 86_400_000L),
            item("now", "Just now", postTime = now),
        )

        // The row renders `relativeTimestamp(context, now, postTime)`. The clamp and
        // the arithmetic under it are RelativeTimestampTest's job; this pins that the
        // rendered text really is the resolved resource on the graph's clock.
        composeRule.onNodeWithText(string(R.string.time_minutes_short, 5)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.time_hours_short, 3)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.time_days_short, 2)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.time_now)).assertIsDisplayed()
    }

    @Test
    fun downThenLeftDismissesTheRowTheFocusMovedTo() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA), item("b", BETA), item("c", GAMMA))
        composeRule.awaitListFocus("notif_a")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)

        val undoHint = string(R.string.notifications_undo_hint)
        composeRule.onNode(hasTestTag("notif_b") and hasAnyDescendant(hasText(undoHint)))
            .assertIsDisplayed()
        composeRule.onAllNodesWithText(undoHint).assertCountEquals(1)
        // The optimistic removal, not just a repaint: the real repository is pending.
        assertEquals(setOf("b"), repository.pendingDismissals.value)
    }

    @Test
    fun rightUndoesThePendingDismissAndTheRowStopsAdvertisingIt() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA), item("b", BETA))
        composeRule.awaitListFocus("notif_a")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        val undoHint = string(R.string.notifications_undo_hint)
        composeRule.onAllNodesWithText(undoHint).assertCountEquals(1)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)

        composeRule.onAllNodesWithText(undoHint).assertCountEquals(0)
        assertEquals(emptySet<String>(), repository.pendingDismissals.value)
    }

    @Test
    fun aRowWithNoContentIntentToastsInsteadOfFailingSilently() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA))                 // contentIntent defaults to null
        composeRule.awaitListFocus("notif_a")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(string(R.string.msg_cannot_open), ShadowToast.getTextOfLatestToast())
        assertNull("no content intent may start anything", nextActivityIntent())
    }

    @Test
    fun aCanceledPendingIntentToastsInsteadOfCrashing() {
        leaveSetup()
        grantListenerAccess()
        val canceled = intentFor(BETA).also { it.cancel() }
        seed(item("b", BETA, contentIntent = canceled))
        composeRule.awaitListFocus("notif_b")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        // PendingIntent.send throws CanceledException; the activity converts the
        // failure into the same toast rather than crashing on the real screen.
        assertEquals(string(R.string.msg_cannot_open), ShadowToast.getTextOfLatestToast())
        assertNull(nextActivityIntent())
    }

    @Test
    fun openingANotificationOptsIntoBalAndToastsWhenThePanelStaysResumed() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        composeRule.awaitListFocus("notif_a")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        val started = shadowOf(composeRule.activity).peekNextStartedActivityForResult()
        assertNotNull("the content intent must start its activity", started)
        assertEquals(uriFor(ALPHA), started?.intent?.data)
        val options = requireNotNull(started?.options) {
            "the send must carry an ActivityOptions bundle"
        }
        val parsed = ActivityOptions::class.java
            .getMethod("fromBundle", Bundle::class.java)
            .invoke(null, options) as ActivityOptions
        assertEquals(
            "the launch must opt in to a background activity start",
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
            parsed.pendingIntentBackgroundActivityStartMode,
        )

        // PendingIntent.send() is asynchronous IPC, so no error toast may fire
        // synchronously while AMS has not yet paused the panel.
        assertNull(
            "must not toast immediately after PendingIntent.send",
            ShadowToast.getTextOfLatestToast(),
        )

        // Robolectric records the start without moving the panel, which is the
        // still-resumed case a refused launch leaves behind. Once the grace
        // window elapses with the panel still resumed, it must not be a silent no-op.
        composeRule.runOnUiThread {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(OPEN_CHECK_DELAY_MS + 100))
        }
        composeRule.waitForIdle()
        assertEquals(string(R.string.msg_cannot_open), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun openingANotificationDoesNotToastWhenThePanelPauses() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        composeRule.awaitListFocus("notif_a")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertNotNull(
            "the content intent must start its activity",
            shadowOf(composeRule.activity).peekNextStartedActivityForResult(),
        )
        assertNull(
            "must not toast immediately after PendingIntent.send",
            ShadowToast.getTextOfLatestToast(),
        )

        // AMS pauses the panel as the target activity launches, cancelling the
        // deferred still-resumed check before its grace period expires.
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        composeRule.runOnUiThread {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(OPEN_CHECK_DELAY_MS + 100))
        }
        assertNull(
            "pausing within the grace window must suppress the error toast",
            ShadowToast.getTextOfLatestToast(),
        )

        // Returning to the panel later must not fire a stale check either.
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.runOnUiThread {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(OPEN_CHECK_DELAY_MS + 100))
        }
        composeRule.waitForIdle()
        assertNull(
            "resuming later must not trigger a cancelled open check",
            ShadowToast.getTextOfLatestToast(),
        )
    }

    @Test
    fun upFromTheFirstRowWrapsToTheLastAndOkOpensThatOne() {
        leaveSetup()
        grantListenerAccess()
        seed(
            item("a", ALPHA, contentIntent = intentFor(ALPHA)),
            item("b", BETA, contentIntent = intentFor(BETA)),
            item("c", GAMMA, contentIntent = intentFor(GAMMA)),
        )
        composeRule.awaitListFocus("notif_a")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_UP)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(uriFor(GAMMA), nextActivityIntent()?.data)
        assertNull("only the focused row's own intent may fire", nextActivityIntent())

        // Down from the last row wraps to the first, so the next OK is row one.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(uriFor(ALPHA), nextActivityIntent()?.data)
    }

    @Test
    fun aHeldDownKeyMovesEveryRowItRepeatsTo() {
        leaveSetup()
        grantListenerAccess()
        seed(
            item("a", ALPHA),
            item("b", BETA),
            item("c", GAMMA),
            item("d", DELTA),
            item("e", ECHO),
        )
        composeRule.awaitListFocus("notif_a")

        // Four key-downs: one initial press and three auto-repeats, over five rows
        // so the last one cannot be confused with a wrap. Directions are
        // deliberately unguarded — if they were, holding one would not scroll.
        composeRule.holdHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN, repeats = 3)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)

        val undoHint = string(R.string.notifications_undo_hint)
        composeRule.onNode(hasTestTag("notif_e") and hasAnyDescendant(hasText(undoHint)))
            .assertIsDisplayed()
        assertEquals(setOf("e"), repository.pendingDismissals.value)
    }

    @Test
    fun aHeldOkKeyOpensTheNotificationOnlyOnce() {
        leaveSetup()
        grantListenerAccess()
        seed(
            item("a", ALPHA, contentIntent = intentFor(ALPHA)),
            item("b", BETA, contentIntent = intentFor(BETA)),
            item("c", GAMMA, contentIntent = intentFor(GAMMA)),
        )
        composeRule.awaitListFocus("notif_a")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)

        // The family-wide bug: an action key that fires on every auto-repeat.
        composeRule.holdHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER, repeats = 3)
        assertEquals(uriFor(BETA), nextActivityIntent()?.data)
        assertNull("a held OK must open one notification, not four", nextActivityIntent())

        // ...and a second, deliberate press still acts: the guard is on the repeat,
        // never on the key.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(uriFor(BETA), nextActivityIntent()?.data)
    }

    // --- Page flipping, back, and the global keys ---------------------------------------------

    @Test
    fun aHeldCallKeyFlipsThePanelOnceAndIgnoresItsAutoRepeats() {
        leaveSetup()
        composeRule.holdHardwareKey(KeyEvent.KEYCODE_CALL, repeats = 1)
        // Call *toggles*, so one initial press plus one auto-repeat that was not
        // ignored would land back on Notifications. Landing on Quick settings is
        // therefore the assertion, not merely plausible. (A second flip is not
        // attempted: the machine debounces a summon against wall time, and the
        // graph's clock is fixed, so only the first flip in a test is possible.)
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertDoesNotExist()
    }

    @Test
    fun aHeldPoundKeyTogglesTheSettingsScreenOnceAndIgnoresItsAutoRepeats() {
        leaveSetup()

        // # toggles, so an acted-on auto-repeat would push and pop in one gesture.
        composeRule.holdHardwareKey(KeyEvent.KEYCODE_POUND, repeats = 1)
        composeRule.onAllNodesWithText(THEME_ROW).onFirst().assertIsDisplayed()
        composeRule.awaitListFocus("row_${RowIds.THEME}")

        composeRule.holdHardwareKey(KeyEvent.KEYCODE_POUND, repeats = 1)
        composeRule.onNodeWithText(THEME_ROW).assertDoesNotExist()
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
    }

    @Test
    fun theGlobalKeysAreConsumedAndBackAtTheRootClosesThePanel() {
        leaveSetup()

        // Call is assigned (flips to the other root page) and consumed. The effect
        // is asserted alongside the consumption so an unrelated handler eating the
        // key cannot satisfy the claim.
        assertConsumed(keyConsumed(KeyEvent.KEYCODE_CALL), "Call at the root")
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()

        // * is unassigned: AppController.handleKey(Star) is a deliberate no-op
        // (guidelines §1), but PanelActivity.onKeyDown returns true for KEYCODE_STAR
        // before consulting the result, so the Activity boundary consumes it and the
        // platform never sees it. Assert that, with the no-op as its effect.
        assertConsumed(keyConsumed(KeyEvent.KEYCODE_STAR), "* at the root")
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()

        // # is assigned (opens Settings) and consumed.
        assertConsumed(keyConsumed(KeyEvent.KEYCODE_POUND), "# at the root")
        composeRule.onAllNodesWithText(THEME_ROW).onFirst().assertIsDisplayed()

        // Back is deliberately NOT asserted as unconsumed: PanelActivity has no
        // KEYCODE_BACK branch, so the event reaches the framework's own onKeyDown,
        // which claims it. Assert its consequence instead. Here the pushed Settings
        // screen is popped first; then Back at the root — with nothing for
        // PanelRoot's BackHandler (enabled only while the stack can pop) to do —
        // closes the panel, which is the documented behaviour (device checklist:
        // "Press BACK -> panel closes").
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        assertEquals(Lifecycle.State.RESUMED, composeRule.activity.lifecycle.currentState)
        composeRule.onAllNodesWithText(string(R.string.title_quick_settings)).onFirst()
            .assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        assertTrue(
            "Back at the root has nothing to pop, so the panel closes",
            composeRule.activity.isFinishing,
        )
    }

    @Test
    fun backPopsThePushedSettingsScreenAndAnInterruptionReturnsToThePanel() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)

        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
        composeRule.onNodeWithText(THEME_ROW).assertDoesNotExist()

        // And a non-own-jump interruption drops a pushed screen rather than
        // stranding the user on it when they come back.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        resumePanel()
        composeRule.onNodeWithText(THEME_ROW).assertDoesNotExist()
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
    }

    @Test
    fun withHardwareShortcutsOffAHardwareKeyDoesNotHijackTheScreen() {
        leaveSetup()
        setHardwareShortcutsEnabled(false)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.onNodeWithText(THEME_ROW).assertDoesNotExist()

        setHardwareShortcutsEnabled(true)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.onAllNodesWithText(THEME_ROW).onFirst().assertIsDisplayed()
    }

    // --- Quick settings rows --------------------------------------------------------------------

    @Test
    fun rightAndLeftStepTheBrightnessSliderThroughTheRealController() {
        leaveSetup()
        openQuickSettings()

        composeRule.onNodeWithText("50%").assertIsDisplayed()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeRule.onNodeWithText("60%").assertIsDisplayed()
        composeRule.onNodeWithText("50%").assertDoesNotExist()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        composeRule.onNodeWithText("50%").assertIsDisplayed()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        composeRule.onNodeWithText("40%").assertIsDisplayed()
    }

    @Test
    fun anAutoRotateToggleWritesThroughToThePlatformBoundary() {
        val platform = systemSettings as FakeSystemSettingsOps
        platform.rotate = false
        leaveSetup()
        openQuickSettings()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertTrue("the row action must reach the ops the graph bound", platform.rotate)
    }

    @Test
    fun theNumberShortcutActivatesTheRowItSelects() {
        val dnd = dndOps as FakeDndOps
        assertFalse(dnd.active)
        leaveSetup()
        openQuickSettings()

        // "5" is the Do Not Disturb row, and the toggle is visible only through the
        // ops the graph bound: the row that moved must be the row that acted.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_5)

        assertTrue("the digit must act on the row it selected", dnd.active)
    }

    @Test
    fun aRefusedAutoRotateRowShowsItsReasonAndOpensTheRealWriteSettingsGrant() {
        (systemSettings as FakeSystemSettingsOps).writable = false
        leaveSetup()
        // onStart re-reads the rows, so the row now knows it is not permitted. This
        // is the production refresh trigger, not a poke at the controller — and it
        // has to happen before the flip, because the panel's flip is debounced
        // against the fixed test clock, so a second Call in one test does nothing.
        resumePanel()
        openQuickSettings()

        val writeReasons = composeRule.onAllNodesWithText(string(R.string.reason_needs_write_settings))
        writeReasons.assertCountEquals(2)
        writeReasons[0].assertIsDisplayed()
        writeReasons[1].assertIsDisplayed()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        val grant = nextAppIntent()
        assertEquals(Settings.ACTION_MANAGE_WRITE_SETTINGS, grant?.action)
        assertEquals("package:${context().packageName}", grant?.data?.toString())
    }

    // --- Settings screen, through the real DataStore -------------------------------------------

    @Test
    fun cyclingTheHintBarStyleOffIsPersistedAndReadBackByTheScreen() {
        val otherPage = string(R.string.common_other_page)
        openSettings()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithText(otherPage).assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitHintStyle(HintBarStyle.COMPACT)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitHintStyle(HintBarStyle.OFF)

        // Read back through the app root's own collection of the store, on a screen
        // composed after the write: the hint bar is gone here too, so it cannot be a
        // stale Settings screen.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(otherPage).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onAllNodesWithText(otherPage).assertCountEquals(0)
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        composeRule.onNodeWithText(otherPage).assertDoesNotExist()
    }

    @Test
    fun cyclingTheThemeIsPersistedInTheRealDataStore() {
        openSettings()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitTheme(ThemeMode.LIGHT)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitTheme(ThemeMode.DARK)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        awaitTheme(ThemeMode.LIGHT)
    }

    @Test
    fun settingChoiceRowsAdvertiseChangeAndTheArrowsCycleTheTheme() {
        openSettings()

        composeRule.onNodeWithText("←→").assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.hint_change)).assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitTheme(ThemeMode.LIGHT)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        awaitTheme(ThemeMode.SYSTEM)

        repeat(2) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.onNodeWithTag("row_${RowIds.JUMP_WIFI}").assertIsSelected()
        composeRule.onAllNodesWithText("←→").assertCountEquals(0)
    }

    @Test
    fun theSettingsChangeHintCyclesTheFocusedChoiceRow() {
        openSettings()

        composeRule.onNodeWithText("←→").performClick()

        awaitTheme(ThemeMode.LIGHT)
    }

    @Test
    fun theQuickSettingsChangeHintAdvancesTheFocusedRow() {
        leaveSetup()
        openQuickSettings()

        composeRule.onNodeWithText("50%").assertIsDisplayed()
        composeRule.onNodeWithText("←→").performClick()
        composeRule.onNodeWithText("60%").assertIsDisplayed()
    }

    // --- helpers ---------------------------------------------------------------------------------

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int, vararg args: Any): String =
        if (args.isEmpty()) context().getString(id) else context().getString(id, *args)

    private fun leaveSetup() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
    }

    private fun openQuickSettings() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")
    }

    private fun openSettings() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
    }

    /**
     * The panel's gate is notification *listener* access, which is a Secure setting
     * rather than a runtime permission, so `grantNotificationPermission` is not the
     * helper for this screen — `PermissionChecker` never reads POST_NOTIFICATIONS.
     */
    private fun grantListenerAccess() {
        val context = context()
        Settings.Secure.putString(
            context.contentResolver,
            "enabled_notification_listeners",
            "${context.packageName}/$INTERCEPTOR_CLASS",
        )
        resumePanel()
    }

    /** A pause/resume, which is the real trigger for `onResume`'s re-read of the grants. */
    private fun resumePanel() {
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    private fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        composeRule.waitForIdle()
    }

    private fun item(
        key: String,
        title: String,
        postTime: Long = clock.millis(),
        contentIntent: PendingIntent? = null,
    ) = NotificationItem(
        key = key,
        appName = APP_NAME,
        icon = null,
        title = title,
        body = "body of $title",
        postTime = postTime,
        contentIntent = contentIntent,
    )

    private fun uriFor(title: String) = Uri.parse("panel-probe://$title")

    private fun intentFor(title: String): PendingIntent = PendingIntent.getActivity(
        context(),
        title.hashCode(),
        Intent("com.crowleysimon.panel.PROBE", uriFor(title)),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun nextActivityIntent(): Intent? {
        var started: Intent? = null
        composeRule.runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    private fun nextAppIntent(): Intent? {
        var started: Intent? = null
        composeRule.runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    /** [keyCode], returning whether the app consumed the press (inline: no shared base). */
    private fun keyConsumed(keyCode: Int, repeatCount: Int = 0): Boolean {
        var consumed = false
        composeRule.runOnUiThread {
            consumed = composeRule.activity.dispatchKey(keyCode, repeatCount)
        }
        composeRule.waitForIdle()
        return consumed
    }

    /**
     * The write lands on the DataStore's own scope, and this clock is fixed, so the
     * screen is the thing that proves the value arrived. Collecting into a reference
     * keeps the poll off the main thread — `runBlocking { flow.first() }` inside
     * `waitUntil` starves the very write it is waiting for.
     */
    private fun awaitHintStyle(expected: HintBarStyle) =
        awaitStoreValue({ settingsStore.hintBarStyle.first() }, expected, "the hint bar style")

    private fun awaitTheme(expected: ThemeMode) =
        awaitStoreValue({ settingsStore.themeMode.first() }, expected, "the theme")

    /**
     * The write lands on the DataStore's own scope, so the read has to leave room
     * for it — and it must not sit inside `waitUntil`, whose loop starves the very
     * write it is polling for.
     */
    private fun <T> awaitStoreValue(read: suspend () -> T, expected: T, what: String) {
        val deadline = System.nanoTime() + STORE_TIMEOUT_NANOS
        var seen: T? = null
        while (System.nanoTime() < deadline) {
            seen = runBlocking { read() }
            if (seen == expected) return
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals("$what must reach the real DataStore", expected, seen)
    }

    /**
     * `hardwareShortcutsEnabled` has no writer anywhere in `main/`, so reaching the
     * flag the Activity actually consults means reaching the field itself. It is
     * reached, not replaced: `handleKey` still runs, on the real navigator, deciding
     * against the real screen.
     */
    private fun setHardwareShortcutsEnabled(enabled: Boolean) {
        val controller = PanelActivity::class.java.getDeclaredField("controller")
            .apply { isAccessible = true }
            .get(composeRule.activity)
        controller.javaClass.getDeclaredField("hardwareShortcutsEnabled")
            .apply { isAccessible = true }
            .setBoolean(controller, enabled)
    }

    private companion object {
        const val STORE_TIMEOUT_NANOS = 10_000_000_000L
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
        const val APP_NAME = "ProbeApp"
        const val THEME_ROW = "1 Theme"
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val GAMMA = "Gamma"
        const val DELTA = "Delta"
        const val ECHO = "Echo"
    }
}
