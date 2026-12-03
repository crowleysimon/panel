package com.crowleysimon.panel.key

import android.view.KeyEvent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyLearningTest {

    @After
    fun resetGlobalState() {
        KeyLearningState.startLearning()   // also clears the recorded key
        KeyLearningState.stopLearning()
    }

    @Test
    fun `decideKey passes through when nothing is configured`() {
        assertEquals(
            KeyDecision.Pass,
            decideKey(KeyEvent.KEYCODE_MENU, UNSET_KEY_CODE, learning = false),
        )
        assertEquals(
            KeyDecision.Pass,
            decideKey(KeyEvent.KEYCODE_UNKNOWN, UNSET_KEY_CODE, learning = false),
        )
    }

    @Test
    fun `decideKey opens panel only on exact configured match`() {
        assertEquals(
            KeyDecision.OpenPanel,
            decideKey(KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_MENU, learning = false),
        )
        assertEquals(
            KeyDecision.Pass,
            decideKey(KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_MENU, learning = false),
        )
    }

    @Test
    fun `decideKey records and passes through while learning`() {
        assertEquals(
            KeyDecision.Record(KeyEvent.KEYCODE_MENU),
            decideKey(KeyEvent.KEYCODE_MENU, UNSET_KEY_CODE, learning = true),
        )
        // Learning wins over an existing configuration so re-learning is never hijacked.
        assertEquals(
            KeyDecision.Record(KeyEvent.KEYCODE_ENTER),
            decideKey(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MENU, learning = true),
        )
    }

    @Test
    fun `learning keeps the captured key when navigation and OK are pressed`() {
        KeyLearningState.startLearning()
        recordFromDecision(KeyEvent.KEYCODE_MENU)
        assertEquals(KeyEvent.KEYCODE_MENU, KeyLearningState.recorded.value)

        listOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_HOME,
        ).forEach { keyCode ->
            assertEquals(
                "key $keyCode must pass through while learning",
                KeyDecision.Pass,
                decideKey(keyCode, UNSET_KEY_CODE, learning = true),
            )
            assertEquals(
                "an already configured control key must not open the panel while learning",
                KeyDecision.Pass,
                decideKey(keyCode, keyCode, learning = true),
            )
            recordFromDecision(keyCode)
            assertEquals(
                "key $keyCode must not replace the captured key",
                KeyEvent.KEYCODE_MENU,
                KeyLearningState.recorded.value,
            )
        }

        assertEquals(
            "ENTER is the panel button on the F25 and must still be captured",
            KeyDecision.Record(KeyEvent.KEYCODE_ENTER),
            decideKey(KeyEvent.KEYCODE_ENTER, UNSET_KEY_CODE, learning = true),
        )
    }

    @Test
    fun `learning captures recorded keys and stops recording afterwards`() {
        KeyLearningState.startLearning()
        assertTrue(KeyLearningState.learning.value)
        assertNull(KeyLearningState.recorded.value)

        KeyLearningState.record(KeyEvent.KEYCODE_MENU)
        assertEquals(KeyEvent.KEYCODE_MENU, KeyLearningState.recorded.value)

        KeyLearningState.record(KeyEvent.KEYCODE_HOME)      // last press wins
        assertEquals(KeyEvent.KEYCODE_HOME, KeyLearningState.recorded.value)

        KeyLearningState.stopLearning()
        assertFalse(KeyLearningState.learning.value)
        KeyLearningState.record(KeyEvent.KEYCODE_CAMERA)    // ignored once stopped
        assertEquals(KeyEvent.KEYCODE_HOME, KeyLearningState.recorded.value)
    }

    @Test
    fun `startLearning clears the previous result`() {
        KeyLearningState.startLearning()
        KeyLearningState.record(KeyEvent.KEYCODE_MENU)
        KeyLearningState.startLearning()                    // pressing "learn" again restarts clean
        assertNull(KeyLearningState.recorded.value)
    }

    @Test
    fun `key up of an owned key is consumed but never opens again`() {
        assertEquals(
            KeyDecision.Consume,
            interceptKey(
                action = KeyEvent.ACTION_UP,
                repeatCount = 0,
                keyCode = KeyEvent.KEYCODE_MENU,
                configured = KeyEvent.KEYCODE_MENU,
                learning = false,
            ),
        )
    }

    @Test
    fun `key up of an unowned or learning key passes through`() {
        assertEquals(
            KeyDecision.Pass,
            interceptKey(
                action = KeyEvent.ACTION_UP,
                repeatCount = 0,
                keyCode = KeyEvent.KEYCODE_HOME,
                configured = KeyEvent.KEYCODE_MENU,
                learning = false,
            ),
        )
        assertEquals(
            KeyDecision.Pass,
            interceptKey(
                action = KeyEvent.ACTION_UP,
                repeatCount = 0,
                keyCode = KeyEvent.KEYCODE_MENU,
                configured = KeyEvent.KEYCODE_MENU,
                learning = true,
            ),
        )
    }

    @Test
    fun `key down of an owned key opens exactly once - repeats are consumed`() {
        assertEquals(
            KeyDecision.OpenPanel,
            interceptKey(
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 0,
                keyCode = KeyEvent.KEYCODE_MENU,
                configured = KeyEvent.KEYCODE_MENU,
                learning = false,
            ),
        )
        assertEquals(
            KeyDecision.Consume,
            interceptKey(
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 3,
                keyCode = KeyEvent.KEYCODE_MENU,
                configured = KeyEvent.KEYCODE_MENU,
                learning = false,
            ),
        )
        assertEquals(
            KeyDecision.Pass,
            interceptKey(
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 3,
                keyCode = KeyEvent.KEYCODE_HOME,
                configured = KeyEvent.KEYCODE_MENU,
                learning = false,
            ),
        )
    }

    @Test
    fun `unconfigured key down still records while learning`() {
        assertEquals(
            KeyDecision.Record(KeyEvent.KEYCODE_MENU),
            interceptKey(
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 0,
                keyCode = KeyEvent.KEYCODE_MENU,
                configured = UNSET_KEY_CODE,
                learning = true,
            ),
        )
    }

    private fun recordFromDecision(keyCode: Int) {
        val decision = decideKey(keyCode, UNSET_KEY_CODE, learning = true)
        if (decision is KeyDecision.Record) KeyLearningState.record(decision.keyCode)
    }
}
