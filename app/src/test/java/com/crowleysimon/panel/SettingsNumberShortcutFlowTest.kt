package com.crowleysimon.panel

import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.ThemeMode
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.holdHardwareKey
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.pressHardwareKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The number shortcut on the pushed Settings screen, at the layer the bug lived.
 *
 * A digit both moves the selection and confirms, in one dispatch, *before* the
 * `selectedIndex` parameter of [SettingsContent] can be recomposed. Routing that
 * confirmation through the stale parameter therefore acted on whichever row was
 * selected before the key — pressing `3` (Wi-Fi) from the panel-setup row opened
 * panel setup instead. The screen now routes through the confirmed item's own
 * index, and this is the test that says so.
 *
 * A `JumpRow` is used deliberately: these jumps are started from the
 * *application* context, so the shadow that records them is
 * [nextAppStartedIntent], not the activity's own. A `ChoiceRow` cannot be used,
 * because a centre press on one routes to `null` and the stale-index path would
 * be a no-op there too — the bug would pass for the wrong reason.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class SettingsNumberShortcutFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @Inject
    lateinit var settingsStore: SettingsStore

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        KeyLearningState.startLearning()
        KeyLearningState.stopLearning()
    }

    @Test
    fun aDigitOnAJumpRowActsOnThatRowAndNotOnTheRowSelectedBefore() {
        openSettings()
        // Six downs: row 6 is "7 Open panel setup →", a JumpRow too. A confirmation
        // routed through the stale selection would therefore *do* something —
        // push Setup — which is exactly the failure being pinned.
        repeat(6) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        // The list-focus wait only proves the list is live. The stale-index bug has
        // an observable consequence only if the walk really landed on PANEL_SETUP
        // (a JumpRow): were it a ChoiceRow, the stale path would be inert and the
        // test would pass under the very bug it exists to catch. Assert the
        // selection itself.
        composeRule.onNodeWithTag("row_${RowIds.PANEL_SETUP}").assertIsSelected()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_3)

        // Wi-Fi is the consequence the pressed digit named.
        assertEquals(Settings.ACTION_WIFI_SETTINGS, nextAppIntent()?.action)
        // ...and the row it must *not* have opened.
        composeRule.onAllNodesWithText("Panel setup").onFirst().assertDoesNotExist()
    }

    @Test
    fun aDigitOnAJumpRowActsFromTheFirstRowWhereACentrePressWouldBeInert() {
        openSettings()
        // The selection is still on Theme, a ChoiceRow whose centre press routes
        // to null. So the stale path is a silent no-op here and the fixed path is
        // the only one that can start an intent at all.
        composeRule.awaitListFocus("row_${RowIds.THEME}")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_3)

        assertEquals(Settings.ACTION_WIFI_SETTINGS, nextAppIntent()?.action)
    }

    @Test
    fun aDigitStillOnlyMovesTheSelectionForARowItCannotActivate() {
        openSettings()
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        // Start on another row, so "the selection moved" is observable: pressing
        // "1" while row 1 is already selected cannot show a move.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)

        // "1" is the Theme ChoiceRow. A centre press on a ChoiceRow is inert, so
        // the shortcut must move the focus to Theme and nothing else — pinning the
        // half of the behaviour that is *not* "always act on the pressed row".
        composeRule.pressHardwareKey(KEYCODE_1)
        assertNull("a ChoiceRow has no centre action to run", nextAppIntent())

        // The move is observable through the row it moved to: a Right now cycles
        // the Theme. Had the selection stayed on row 2, that Right would have
        // cycled the Hint bar style instead and the theme would not have changed.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitTheme(ThemeMode.LIGHT)
    }

    @Test
    fun aHeldDigitRunsTheJumpOnce() {
        openSettings()
        composeRule.awaitListFocus("row_${RowIds.THEME}")

        // Initial press plus three auto-repeats, each its own main-loop message.
        composeRule.holdHardwareKey(KEYCODE_3, repeats = 3)

        assertEquals(Settings.ACTION_WIFI_SETTINGS, nextAppIntent()?.action)
        assertNull("a held digit must not re-run the jump once per repeat", nextAppIntent())
    }

    private fun openSettings() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)      // leave Setup
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
    }

    /** Our jumps start via the application context, which ShadowActivity ignores. */
    private fun nextAppIntent(): Intent? {
        var started: Intent? = null
        composeRule.runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    /**
     * The write lands on the DataStore's own scope, so the read has to leave room
     * for it — and it must not sit inside `waitUntil`, whose loop starves the very
     * write it is polling for.
     */
    private fun awaitTheme(expected: ThemeMode) {
        val deadline = System.nanoTime() + STORE_TIMEOUT_NANOS
        var seen: ThemeMode? = null
        while (System.nanoTime() < deadline) {
            seen = runBlocking { settingsStore.themeMode.first() }
            if (seen == expected) return
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals("the moved-to row's action must reach the real DataStore", expected, seen)
    }

    private companion object {
        const val KEYCODE_1 = KeyEvent.KEYCODE_1
        const val KEYCODE_3 = KeyEvent.KEYCODE_3
        const val STORE_TIMEOUT_NANOS = 10_000_000_000L
    }
}
