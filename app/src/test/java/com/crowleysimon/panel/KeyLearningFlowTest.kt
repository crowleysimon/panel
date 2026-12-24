package com.crowleysimon.panel

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.key.KeyInterceptor
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.holdHardwareKey
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.pressHardwareKey
import com.crowleysimon.panel.testing.setAccessibilityGranted
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tier 4 for learning a panel button: the real Setup screen drives the real
 * [KeyLearningState], the real [KeyInterceptor] receives the key, and the captured
 * keycode lands in the real DataStore and is read back by the screen that shows it.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class KeyLearningFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @Inject
    lateinit var settingsStore: SettingsStore

    @Before
    fun setUp() {
        hiltRule.inject()
        resetLearning()
    }

    @After
    fun tearDown() {
        resetLearning()
    }

    @Test
    fun theListenerRowFlipsToGrantedOnceTheRealSettingIsSet() {
        composeRule.awaitListFocus("setup_row_0")
        // Row 0 specifically, not a count: Robolectric already grants "modify system
        // settings", and the list is a LazyColumn, so a count would be a statement
        // about the environment and the viewport rather than about the screen.
        composeRule.onNode(rowWithStatus(R.string.setup_pending)).assertIsDisplayed()
        composeRule.onNode(rowWithStatus(R.string.setup_granted)).assertDoesNotExist()

        grantListenerAccess()
        // The interruption dropped Setup, so walk the production way back to it:
        // # for Settings, then the "7" number shortcut onto the setup row.
        openSetup()

        composeRule.onNode(rowWithStatus(R.string.setup_granted)).assertIsDisplayed()
        composeRule.onNode(rowWithStatus(R.string.setup_pending)).assertDoesNotExist()
    }

    @Test
    fun aHeldOkStartsKeyLearningOnceAndDoesNotImmediatelyStopIt() {
        focusTheButtonRow()

        // Row 4 is the panel button: not learning -> StartLearning, learning with
        // nothing captured -> StopLearning. An auto-repeat that acted would start
        // and immediately stop, which is what this asserts against.
        composeRule.holdHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER, repeats = 1)

        assertTrue("the initial press must start listening", KeyLearningState.learning.value)
        composeRule.onNodeWithText(string(R.string.setup_key_listening)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.setup_key_unset)).assertDoesNotExist()
    }

    @Test
    fun learningHintsOfferOkStopInsteadOfTheInertGlobalShortcuts() {
        focusTheButtonRow()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(KeyLearningState.learning.value)

        composeRule.onNodeWithText("OK").assertIsDisplayed()
        composeRule.onNodeWithText("Stop").assertIsDisplayed()
        composeRule.onNodeWithText("Call").assertDoesNotExist()
        composeRule.onNodeWithText("#").assertDoesNotExist()

        composeRule.onNodeWithText("OK").performClick()

        assertFalse("the OK hint must stop an empty session", KeyLearningState.learning.value)
        composeRule.onNodeWithText(string(R.string.setup_key_unset)).assertIsDisplayed()
    }

    @Test
    fun learningHintsOfferOkSaveWhenAKeyWasCaptured() {
        focusTheButtonRow()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(KeyLearningState.learning.value)

        newInterceptor().pressFromMainThread(KeyEvent.KEYCODE_MENU)

        composeRule.onNodeWithText("OK").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsDisplayed()
        composeRule.onNodeWithText("Call").assertDoesNotExist()
        composeRule.onNodeWithText("#").assertDoesNotExist()

        composeRule.onNodeWithText("OK").performClick()

        awaitStoredKey(KeyEvent.KEYCODE_MENU)
        assertFalse("the OK hint must save a captured key", KeyLearningState.learning.value)
        composeRule.onNodeWithText(string(R.string.setup_key_saved, "Menu"))
            .assertIsDisplayed()
    }

    @Test
    fun pressingOkAgainWhileListeningWithNothingCapturedStopsTheSession() {
        focusTheButtonRow()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(KeyLearningState.learning.value)
        composeRule.onNodeWithText(string(R.string.setup_key_listening)).assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertFalse(
            "a second OK with nothing captured stops learning",
            KeyLearningState.learning.value,
        )
        composeRule.onNodeWithText(string(R.string.setup_key_unset)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.setup_key_listening)).assertDoesNotExist()
    }

    @Test
    fun theCapturedButtonIsSavedToTheRealStoreAndReadBackByTheScreen() {
        focusTheButtonRow()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(KeyLearningState.learning.value)

        val consumed = newInterceptor().pressFromMainThread(KeyEvent.KEYCODE_MENU)

        // Learning never hijacks: the button belongs to the app underneath.
        assertFalse("a key being learned must pass through", consumed)
        assertNull("learning must not open the panel", nextAppIntent())
        assertEquals(KeyEvent.KEYCODE_MENU, KeyLearningState.recorded.value)
        composeRule.onNodeWithText(string(R.string.setup_key_found, "Menu"))
            .assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        awaitStoredKey(KeyEvent.KEYCODE_MENU)
        assertFalse("saving ends the session", KeyLearningState.learning.value)
        composeRule.onNodeWithText(string(R.string.setup_key_saved, "Menu"))
            .assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.setup_key_listening)).assertDoesNotExist()
    }

    @Test
    fun pressingTheButtonBeingLearnedDoesNotActOnTheLearningRow() {
        focusTheButtonRow()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(KeyLearningState.learning.value)

        // The F25 panel button emits KEYCODE_ENTER (KeyInterceptorConfigTest).
        // The accessibility service records it and lets it through, so the same
        // press reaches the focused learning row, where Compose reads it as OK.
        newInterceptor().pressFromMainThread(KeyEvent.KEYCODE_ENTER)
        assertEquals(KeyEvent.KEYCODE_ENTER, KeyLearningState.recorded.value)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_ENTER)

        assertTrue(
            "the key being learned must not confirm the learning row and stop the session",
            KeyLearningState.learning.value,
        )
        assertEquals(KeyEvent.KEYCODE_ENTER, KeyLearningState.recorded.value)
        composeRule.onNodeWithText(string(R.string.setup_key_found, "Enter"))
            .assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        awaitStoredKey(KeyEvent.KEYCODE_ENTER)
        assertFalse("OK must still save the captured key", KeyLearningState.learning.value)
        composeRule.onNodeWithText(string(R.string.setup_key_saved, "Enter"))
            .assertIsDisplayed()
    }

    @Test
    fun navigationAndVolumeKeysDoNotReplaceTheCapturedButton() {
        focusTheButtonRow()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(KeyLearningState.learning.value)

        val interceptor = newInterceptor()
        interceptor.pressFromMainThread(KeyEvent.KEYCODE_MENU)

        val found = string(R.string.setup_key_found, "Menu")
        assertEquals(KeyEvent.KEYCODE_MENU, KeyLearningState.recorded.value)
        composeRule.onNodeWithText(found).assertIsDisplayed()

        listOf(
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_MUTE,
        ).forEach { keyCode ->
            interceptor.pressFromMainThread(keyCode)
            assertEquals(
                "key $keyCode must not replace the captured panel button",
                KeyEvent.KEYCODE_MENU,
                KeyLearningState.recorded.value,
            )
            composeRule.onNodeWithText(found).assertIsDisplayed()
        }

        // OK still saves through the focused row's normal action.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitStoredKey(KeyEvent.KEYCODE_MENU)
        assertFalse(KeyLearningState.learning.value)
        composeRule.onNodeWithText(string(R.string.setup_key_saved, "Menu"))
            .assertIsDisplayed()
    }

    @Test
    fun aConfigurationChangeKeepsTheLearningSessionAndRecordedKey() {
        focusTheButtonRow()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue("the capture must be live before recreation", KeyLearningState.learning.value)

        newInterceptor().pressFromMainThread(KeyEvent.KEYCODE_MENU)
        assertEquals(KeyEvent.KEYCODE_MENU, KeyLearningState.recorded.value)
        composeRule.onNodeWithText(string(R.string.setup_key_found, "Menu"))
            .assertIsDisplayed()

        // Night mode, font size and locale all recreate the activity. The screen
        // is rebuilt, but the user never left Setup, so the capture must continue.
        composeRule.activityRule.scenario.onActivity { it.recreate() }
        composeRule.waitForIdle()

        assertTrue(
            "a configuration change must not end the capture session",
            KeyLearningState.learning.value,
        )
        assertEquals(
            "the recorded key must survive a configuration change",
            KeyEvent.KEYCODE_MENU,
            KeyLearningState.recorded.value,
        )
        composeRule.onNodeWithText(string(R.string.setup_key_found, "Menu"))
            .assertIsDisplayed()
    }

    @Test
    fun aKeySavedInAnEarlierSessionIsReadBackFromTheRealStore() {
        composeRule.awaitListFocus("setup_row_0")
        val saved = string(R.string.setup_key_saved, "Volume up")
        runBlocking { settingsStore.setConfiguredKeyCode(KeyEvent.KEYCODE_VOLUME_UP) }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(saved).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(saved).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.setup_key_unset)).assertDoesNotExist()
    }

    @Test
    fun aHardwareKeyIsIgnoredWhileAButtonIsBeingLearned() {
        focusTheButtonRow()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(KeyLearningState.learning.value)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.holdHardwareKey(KeyEvent.KEYCODE_POUND, repeats = 2)

        composeRule.onAllNodesWithText(string(R.string.title_setup)).onFirst().assertIsDisplayed()
        composeRule.onNodeWithText(THEME_ROW).assertDoesNotExist()
        assertTrue("a shortcut must not end the capture either", KeyLearningState.learning.value)
    }

    @Test
    fun leavingSetupEndsTheCaptureSessionSoTheHashKeyOpensSettingsAgain() {
        focusTheButtonRow()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue("the session must be live before Back", KeyLearningState.learning.value)

        // Back is never gated by learning, so it drops the screen — but with the
        // session left running, Call and # stay swallowed by the learning gate and
        // the interceptor keeps recording instead of opening the panel, with no
        // in-app route back to Setup to stop it.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)

        assertFalse(
            "leaving Setup must end the capture session",
            KeyLearningState.learning.value,
        )
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)

        composeRule.awaitListFocus("row_${RowIds.THEME}")
        composeRule.onAllNodesWithText(THEME_ROW).onFirst().assertIsDisplayed()
    }

    @Test
    fun theInterceptorOpensThePanelForThePersistedKeyAndRejectsAWrongButton() {
        runBlocking { settingsStore.setConfiguredKeyCode(KeyEvent.KEYCODE_MENU) }
        val interceptor = newInterceptor()
        awaitCachedKey(interceptor, KeyEvent.KEYCODE_MENU)

        assertTrue(
            "the configured key is ours to consume",
            interceptor.pressFromMainThread(KeyEvent.KEYCODE_MENU),
        )
        assertEquals(
            PanelActivity::class.java.name,
            nextAppIntent()?.component?.className,
        )

        assertTrue(
            "an auto-repeat of our own key is swallowed, not a second panel",
            interceptor.pressFromMainThread(KeyEvent.KEYCODE_MENU, repeatCount = 3),
        )
        assertNull("a held key must open the panel exactly once", nextAppIntent())

        assertTrue(
            "the key-up of our own key is swallowed too",
            interceptor.pressFromMainThread(KeyEvent.KEYCODE_MENU, action = KeyEvent.ACTION_UP),
        )
        assertNull(nextAppIntent())

        assertFalse(
            "a button we do not own must reach the app underneath",
            interceptor.pressFromMainThread(KeyEvent.KEYCODE_CAMERA),
        )
        assertNull("a wrong button must not open the panel", nextAppIntent())
    }

    // --- helpers ---------------------------------------------------------------------------------

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int, vararg args: Any): String =
        if (args.isEmpty()) context().getString(id) else context().getString(id, *args)

    private fun resetLearning() {
        KeyLearningState.startLearning()      // also clears the recorded key
        KeyLearningState.stopLearning()
    }

    /** Four downs from the grant rows: row 4 is the panel button. */
    private fun focusTheButtonRow() {
        setAccessibilityGranted(true)
        composeRule.activityRule.scenario.onActivity { it.recreate() }
        composeRule.waitForIdle()
        composeRule.awaitListFocus("setup_row_0")
        repeat(4) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
    }

    /**
     * Six downs and OK, rather than the "7" number shortcut: the shortcut selects
     * the row and then confirms using the selection as it was *before* the press,
     * so on the Settings screen it moves without activating.
     */
    private fun openSetup() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        repeat(6) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitListFocus("setup_row_0")
    }

    private fun grantListenerAccess() {
        val context = context()
        android.provider.Settings.Secure.putString(
            context.contentResolver,
            "enabled_notification_listeners",
            "${context.packageName}/$INTERCEPTOR_CLASS",
        )
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    /**
     * The real service, on the real Hilt graph: `buildService` creates it, so
     * `onCreate` runs and Hilt injects the [SettingsStore] it caches from.
     */
    private fun newInterceptor(): KeyInterceptor =
        Robolectric.buildService(KeyInterceptor::class.java).create().get()

    /**
     * `onKeyEvent` is protected — the framework is its only caller, and Robolectric
     * has no accessibility dispatch to offer — so it is reached by name. What runs
     * behind it is production: the real decision function, the real state object and
     * the real `startActivity`.
     */
    private fun KeyInterceptor.press(
        keyCode: Int,
        repeatCount: Int = 0,
        action: Int = KeyEvent.ACTION_DOWN,
    ): Boolean {
        val now = SystemClock.uptimeMillis()
        return ON_KEY_EVENT.invoke(this, KeyEvent(now, now, action, keyCode, repeatCount))
            as Boolean
    }

    /** A hardware key arrives on the main thread, and so must the state it writes. */
    private fun KeyInterceptor.pressFromMainThread(
        keyCode: Int,
        repeatCount: Int = 0,
        action: Int = KeyEvent.ACTION_DOWN,
    ): Boolean {
        var consumed = false
        composeRule.runOnUiThread { consumed = press(keyCode, repeatCount, action) }
        composeRule.waitForIdle()
        return consumed
    }

    private fun rowWithStatus(labelRes: Int) =
        hasTestTag("setup_row_0") and hasText(string(labelRes))

    /** `onKeyEvent` cannot suspend, so the service mirrors the store into a cache. */
    private fun awaitCachedKey(interceptor: KeyInterceptor, expected: Int) {
        val deadline = System.nanoTime() + CACHE_TIMEOUT_NANOS
        while (System.nanoTime() < deadline) {
            if (CONFIGURED_KEY.getInt(interceptor) == expected) return
            composeRule.waitForIdle()
        }
        assertEquals(
            "the service must mirror the persisted key",
            expected,
            CONFIGURED_KEY.getInt(interceptor),
        )
    }

    private fun awaitStoredKey(expected: Int) {
        val deadline = System.nanoTime() + CACHE_TIMEOUT_NANOS
        var seen: Int? = null
        while (System.nanoTime() < deadline) {
            seen = runBlocking { settingsStore.configuredKeyCode.first() }
            if (seen == expected && !KeyLearningState.learning.value) return
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals("the captured key must reach the real DataStore", expected, seen)
    }

    private fun nextAppIntent(): Intent? {
        var started: Intent? = null
        composeRule.runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    private companion object {
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
        const val THEME_ROW = "1 Theme"
        const val CACHE_TIMEOUT_NANOS = 10_000_000_000L

        val ON_KEY_EVENT = KeyInterceptor::class.java
            .getDeclaredMethod("onKeyEvent", KeyEvent::class.java)
            .apply { isAccessible = true }

        val CONFIGURED_KEY = KeyInterceptor::class.java
            .getDeclaredField("configuredKeyCode")
            .apply { isAccessible = true }
    }
}
