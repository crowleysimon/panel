package com.crowleysimon.panel

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.settings.DndOps
import com.crowleysimon.panel.settings.HintBarStyle
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.SystemSettingsOps
import com.crowleysimon.panel.settings.ThemeMode
import com.crowleysimon.panel.testing.FakeDndOps
import com.crowleysimon.panel.testing.FakeSystemSettingsOps
import com.crowleysimon.panel.testing.assertConsumed
import com.crowleysimon.panel.testing.robots.NotificationsRobot
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.QuickSettingsRobot
import com.crowleysimon.panel.testing.robots.SettingsRobot
import com.crowleysimon.panel.testing.robots.SetupRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.text.SimpleDateFormat
import java.time.Clock
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
    val panelActivity = PanelActivityRobot()

    private val setup = SetupRobot(panelActivity)
    private val notifications = NotificationsRobot(panelActivity)
    private val quickSettings = QuickSettingsRobot(panelActivity)
    private val settings = SettingsRobot(panelActivity)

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
        notifications.assertAccessPromptDisplayed()
        panelActivity.composeRule.onNodeWithText("1 Notification access").assertIsDisplayed()
        notifications.awaitAccessRowFocus()
        notifications.assertAccessRowSelected()

        panelActivity.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, panelActivity.nextAppIntent()?.action)
    }

    @Test
    fun theHeaderShowsTheTimeFromTheClockOnTheGraph() {
        leaveSetup()
        // ScreenHeader renders its subtitle as "  $subtitle" — two leading spaces,
        // deliberately, in all eight apps.
        val clockTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(clock.millis()))
        panelActivity.assertHeaderTimeDisplayed("  $clockTime")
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
        panelActivity.composeRule.onNodeWithText(string(R.string.time_minutes_short, 5)).assertIsDisplayed()
        panelActivity.composeRule.onNodeWithText(string(R.string.time_hours_short, 3)).assertIsDisplayed()
        panelActivity.composeRule.onNodeWithText(string(R.string.time_days_short, 2)).assertIsDisplayed()
        panelActivity.composeRule.onNodeWithText(string(R.string.time_now)).assertIsDisplayed()
    }

    @Test
    fun downThenLeftDismissesTheRowTheFocusMovedTo() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA), item("b", BETA), item("c", GAMMA))
        notifications.awaitNotificationFocus("a")

        notifications.selectNext()
        notifications.dismissFocused()

        notifications.assertUndoHintOnRow("b")
        notifications.assertUndoHintCount(1)
        // The optimistic removal, not just a repaint: the real repository is pending.
        assertEquals(setOf("b"), repository.pendingDismissals.value)
    }

    @Test
    fun rightUndoesThePendingDismissAndTheRowStopsAdvertisingIt() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA), item("b", BETA))
        notifications.awaitNotificationFocus("a")

        notifications.dismissFocused()
        notifications.assertUndoHintCount(1)

        notifications.undoFocused()

        notifications.assertUndoHintCount(0)
        assertEquals(emptySet<String>(), repository.pendingDismissals.value)
    }

    @Test
    fun aRowWithNoContentIntentToastsInsteadOfFailingSilently() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA))                 // contentIntent defaults to null
        notifications.awaitNotificationFocus("a")

        notifications.confirmFocused()

        assertEquals(string(R.string.msg_cannot_open), ShadowToast.getTextOfLatestToast())
        assertNull("no content intent may start anything", panelActivity.nextAppIntent())
    }

    @Test
    fun aCanceledPendingIntentToastsInsteadOfCrashing() {
        leaveSetup()
        grantListenerAccess()
        val canceled = intentFor(BETA).also { it.cancel() }
        seed(item("b", BETA, contentIntent = canceled))
        notifications.awaitNotificationFocus("b")

        notifications.confirmFocused()

        // PendingIntent.send throws CanceledException; the activity converts the
        // failure into the same toast rather than crashing on the real screen.
        assertEquals(string(R.string.msg_cannot_open), ShadowToast.getTextOfLatestToast())
        assertNull(panelActivity.nextAppIntent())
    }

    @Test
    fun openingANotificationOptsIntoBalAndToastsWhenThePanelStaysResumed() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        notifications.awaitNotificationFocus("a")

        notifications.confirmFocused()

        val started = panelActivity.peekNextStartedActivityForResult()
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
        panelActivity.elapseOpenCheck()
        panelActivity.waitForIdle()
        assertEquals(string(R.string.msg_cannot_open), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun openingANotificationDoesNotToastWhenThePanelPauses() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        notifications.awaitNotificationFocus("a")

        notifications.confirmFocused()

        assertNotNull(
            "the content intent must start its activity",
            panelActivity.peekNextStartedActivityForResult(),
        )
        assertNull(
            "must not toast immediately after PendingIntent.send",
            ShadowToast.getTextOfLatestToast(),
        )

        // AMS pauses the panel as the target activity launches, cancelling the
        // deferred still-resumed check before its grace period expires.
        panelActivity.moveTo(Lifecycle.State.STARTED)
        panelActivity.elapseOpenCheck()
        assertNull(
            "pausing within the grace window must suppress the error toast",
            ShadowToast.getTextOfLatestToast(),
        )

        // Returning to the panel later must not fire a stale check either.
        panelActivity.moveTo(Lifecycle.State.RESUMED)
        panelActivity.elapseOpenCheck()
        panelActivity.waitForIdle()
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
        notifications.awaitNotificationFocus("a")

        notifications.selectPrevious()
        notifications.confirmFocused()

        assertEquals(uriFor(GAMMA), panelActivity.nextAppIntent()?.data)
        assertNull("only the focused row's own intent may fire", panelActivity.nextAppIntent())

        // Down from the last row wraps to the first, so the next OK is row one.
        notifications.selectNext()
        notifications.confirmFocused()
        assertEquals(uriFor(ALPHA), panelActivity.nextAppIntent()?.data)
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
        notifications.awaitNotificationFocus("a")

        // Four key-downs: one initial press and three auto-repeats, over five rows
        // so the last one cannot be confused with a wrap. Directions are
        // deliberately unguarded — if they were, holding one would not scroll.
        panelActivity.holdKey(KeyEvent.KEYCODE_DPAD_DOWN, repeats = 3)
        notifications.dismissFocused()

        notifications.assertUndoHintOnRow("e")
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
        notifications.awaitNotificationFocus("a")
        notifications.selectNext()

        // The family-wide bug: an action key that fires on every auto-repeat.
        notifications.holdConfirmFocused(repeats = 3)
        assertEquals(uriFor(BETA), panelActivity.nextAppIntent()?.data)
        assertNull("a held OK must open one notification, not four", panelActivity.nextAppIntent())

        // ...and a second, deliberate press still acts: the guard is on the repeat,
        // never on the key.
        notifications.confirmFocused()
        assertEquals(uriFor(BETA), panelActivity.nextAppIntent()?.data)
    }

    // --- Page flipping, back, and the global keys ---------------------------------------------

    @Test
    fun aHeldCallKeyFlipsThePanelOnceAndIgnoresItsAutoRepeats() {
        leaveSetup()
        panelActivity.holdKey(KeyEvent.KEYCODE_CALL, repeats = 1)
        // Call *toggles*, so one initial press plus one auto-repeat that was not
        // ignored would land back on Notifications. Landing on Quick settings is
        // therefore the assertion, not merely plausible. (A second flip is not
        // attempted: the machine debounces a summon against wall time, and the
        // graph's clock is fixed, so only the first flip in a test is possible.)
        quickSettings.assertQuickSettingsTitleDisplayed()
        notifications.assertNotificationsTitleAbsent()
    }

    @Test
    fun aHeldPoundKeyTogglesTheSettingsScreenOnceAndIgnoresItsAutoRepeats() {
        leaveSetup()

        // # toggles, so an acted-on auto-repeat would push and pop in one gesture.
        panelActivity.holdKey(KeyEvent.KEYCODE_POUND, repeats = 1)
        settings.assertThemeRowDisplayed()
        settings.awaitSettingsFocus()

        panelActivity.holdKey(KeyEvent.KEYCODE_POUND, repeats = 1)
        settings.assertThemeRowAbsent()
        notifications.assertNotificationsTitleDisplayed()
    }

    @Test
    fun theGlobalKeysAreConsumedAndBackAtTheRootClosesThePanel() {
        leaveSetup()

        // Call is assigned (flips to the other root page) and consumed. The effect
        // is asserted alongside the consumption so an unrelated handler eating the
        // key cannot satisfy the claim.
        assertConsumed(panelActivity.dispatchKey(KeyEvent.KEYCODE_CALL), "Call at the root")
        quickSettings.assertQuickSettingsTitleDisplayed()

        // * is unassigned: AppController.handleKey(Star) is a deliberate no-op
        // (guidelines §1), but PanelActivity.onKeyDown returns true for KEYCODE_STAR
        // before consulting the result, so the Activity boundary consumes it and the
        // platform never sees it. Assert that, with the no-op as its effect.
        assertConsumed(panelActivity.dispatchKey(KeyEvent.KEYCODE_STAR), "* at the root")
        quickSettings.assertQuickSettingsTitleDisplayed()

        // # is assigned (opens Settings) and consumed.
        assertConsumed(panelActivity.dispatchKey(KeyEvent.KEYCODE_POUND), "# at the root")
        settings.assertThemeRowDisplayed()

        // Back is deliberately NOT asserted as unconsumed: PanelActivity has no
        // KEYCODE_BACK branch, so the event reaches the framework's own onKeyDown,
        // which claims it. Assert its consequence instead. Here the pushed Settings
        // screen is popped first; then Back at the root — with nothing for
        // PanelRoot's BackHandler (enabled only while the stack can pop) to do —
        // closes the panel, which is the documented behaviour (device checklist:
        // "Press BACK -> panel closes").
        panelActivity.pressKey(KeyEvent.KEYCODE_BACK)
        assertEquals(Lifecycle.State.RESUMED, panelActivity.lifecycleState)
        quickSettings.assertQuickSettingsTitleDisplayed()

        panelActivity.pressKey(KeyEvent.KEYCODE_BACK)
        assertTrue(
            "Back at the root has nothing to pop, so the panel closes",
            panelActivity.isFinishing,
        )
    }

    @Test
    fun backPopsThePushedSettingsScreenAndAnInterruptionReturnsToThePanel() {
        settings.openSettings()

        panelActivity.pressKey(KeyEvent.KEYCODE_BACK)

        notifications.assertNotificationsTitleDisplayed()
        settings.assertThemeRowAbsent()

        // And a non-own-jump interruption drops a pushed screen rather than
        // stranding the user on it when they come back.
        settings.openSettings()
        panelActivity.interruptAndResume()
        settings.assertThemeRowAbsent()
        notifications.assertNotificationsTitleDisplayed()
    }

    @Test
    fun withHardwareShortcutsOffAHardwareKeyDoesNotHijackTheScreen() {
        leaveSetup()
        panelActivity.setHardwareShortcutsEnabled(false)

        panelActivity.pressKey(KeyEvent.KEYCODE_CALL)
        notifications.assertNotificationsTitleDisplayed()
        panelActivity.pressKey(KeyEvent.KEYCODE_POUND)
        settings.assertThemeRowAbsent()

        panelActivity.setHardwareShortcutsEnabled(true)
        panelActivity.pressKey(KeyEvent.KEYCODE_POUND)
        settings.assertThemeRowDisplayed()
    }

    // --- Quick settings rows --------------------------------------------------------------------

    @Test
    fun rightAndLeftStepTheBrightnessSliderThroughTheRealController() {
        leaveSetup()
        quickSettings.openQuickSettings()

        quickSettings.assertBrightnessPercentageDisplayed(50)
        quickSettings.increaseSelectedRow()
        quickSettings.assertBrightnessPercentageDisplayed(60)
        quickSettings.assertBrightnessPercentageAbsent(50)
        quickSettings.decreaseSelectedRow()
        quickSettings.assertBrightnessPercentageDisplayed(50)
        quickSettings.decreaseSelectedRow()
        quickSettings.assertBrightnessPercentageDisplayed(40)
    }

    @Test
    fun anAutoRotateToggleWritesThroughToThePlatformBoundary() {
        val platform = systemSettings as FakeSystemSettingsOps
        platform.rotate = false
        leaveSetup()
        quickSettings.openQuickSettings()

        panelActivity.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        quickSettings.activateSelectedRow()

        assertTrue("the row action must reach the ops the graph bound", platform.rotate)
    }

    @Test
    fun theNumberShortcutActivatesTheRowItSelects() {
        val dnd = dndOps as FakeDndOps
        assertFalse(dnd.active)
        leaveSetup()
        quickSettings.openQuickSettings()

        // "5" is the Do Not Disturb row, and the toggle is visible only through the
        // ops the graph bound: the row that moved must be the row that acted.
        quickSettings.pressNumberShortcut(5)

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
        quickSettings.resumePanel()
        quickSettings.openQuickSettings()

        quickSettings.assertWriteSettingsReasonCount(2)
        panelActivity.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)
        quickSettings.activateSelectedRow()

        val grant = panelActivity.nextAppIntent()
        assertEquals(Settings.ACTION_MANAGE_WRITE_SETTINGS, grant?.action)
        assertEquals("package:${context().packageName}", grant?.data?.toString())
    }

    // --- Settings screen, through the real DataStore -------------------------------------------

    @Test
    fun cyclingTheHintBarStyleOffIsPersistedAndReadBackByTheScreen() {
        settings.openSettings()
        settings.selectNextRow()
        settings.assertHintLabelDisplayed(R.string.common_other_page)

        settings.cycleChoiceForward()
        awaitHintStyle(HintBarStyle.COMPACT)
        settings.cycleChoiceForward()
        awaitHintStyle(HintBarStyle.OFF)

        // Read back through the app root's own collection of the store, on a screen
        // composed after the write: the hint bar is gone here too, so it cannot be a
        // stale Settings screen.
        panelActivity.pressKey(KeyEvent.KEYCODE_POUND)
        settings.awaitHintLabelAbsent(R.string.common_other_page)
        settings.assertHintLabelAbsent(R.string.common_other_page)
        notifications.assertNotificationsTitleDisplayed()

        settings.openSettings()
        settings.assertHintLabelAbsent(R.string.common_other_page)
    }

    @Test
    fun cyclingTheThemeIsPersistedInTheRealDataStore() {
        settings.openSettings()

        settings.cycleChoiceForward()
        awaitTheme(ThemeMode.LIGHT)
        settings.cycleChoiceForward()
        awaitTheme(ThemeMode.DARK)
        settings.cycleChoiceBackward()
        awaitTheme(ThemeMode.LIGHT)
    }

    @Test
    fun settingChoiceRowsAdvertiseChangeAndTheArrowsCycleTheTheme() {
        settings.openSettings()

        settings.assertChoiceHintsDisplayed()

        settings.cycleChoiceForward()
        awaitTheme(ThemeMode.LIGHT)
        settings.cycleChoiceBackward()
        awaitTheme(ThemeMode.SYSTEM)

        settings.moveDown(2)
        settings.assertRowSelected(RowIds.JUMP_WIFI)
        settings.assertChoiceHintsAbsent()
    }

    @Test
    fun theSettingsChangeHintCyclesTheFocusedChoiceRow() {
        settings.openSettings()

        settings.clickChangeHint()

        awaitTheme(ThemeMode.LIGHT)
    }

    @Test
    fun theQuickSettingsChangeHintAdvancesTheFocusedRow() {
        leaveSetup()
        quickSettings.openQuickSettings()

        quickSettings.assertBrightnessPercentageDisplayed(50)
        quickSettings.clickChangeHint()
        quickSettings.assertBrightnessPercentageDisplayed(60)
    }

    // --- helpers ---------------------------------------------------------------------------------

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int, vararg args: Any): String =
        if (args.isEmpty()) context().getString(id) else context().getString(id, *args)

    private fun leaveSetup() = setup.leaveSetup()

    private fun grantListenerAccess() = notifications.grantListenerAccess()

    private fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        panelActivity.waitForIdle()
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

    private fun awaitHintStyle(expected: HintBarStyle) =
        awaitStoreValue({ settingsStore.hintBarStyle.first() }, expected, "the hint bar style")

    private fun awaitTheme(expected: ThemeMode) =
        awaitStoreValue({ settingsStore.themeMode.first() }, expected, "the theme")

    private fun <T> awaitStoreValue(read: suspend () -> T, expected: T, what: String) {
        val deadline = System.nanoTime() + STORE_TIMEOUT_NANOS
        var seen: T? = null
        while (System.nanoTime() < deadline) {
            seen = runBlocking { read() }
            if (seen == expected) return
            Thread.sleep(25)
            panelActivity.waitForIdle()
        }
        assertEquals("$what must reach the real DataStore", expected, seen)
    }

    private companion object {
        const val STORE_TIMEOUT_NANOS = 10_000_000_000L
        const val APP_NAME = "ProbeApp"
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val GAMMA = "Gamma"
        const val DELTA = "Delta"
        const val ECHO = "Echo"
    }
}
