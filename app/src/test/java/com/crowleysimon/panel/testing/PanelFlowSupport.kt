package com.crowleysimon.panel.testing

import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule

/**
 * Waits until the `DpadList` that owns [rowTag] holds focus.
 *
 * A screen asks for focus in a `LaunchedEffect`, so on the frame after a push the
 * list on its way *out* still owns it and swallows whatever key arrives first.
 * Waiting for the focus to land is what turns a key test from a race against the
 * AnimatedContent transition into a deterministic one — and it doubles as the
 * focus assertion, since the focus has to be inside the screen under test.
 */
fun ComposeTestRule.awaitListFocus(rowTag: String, timeoutMillis: Long = 5_000) {
    waitUntil(timeoutMillis) {
        onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Focused, true) and
                hasAnyDescendant(hasTestTag(rowTag)),
        ).fetchSemanticsNodes().isNotEmpty()
    }
    waitForIdle()
}

/** One hardware press, down and up, through the Activity's own `dispatchKeyEvent`. */
fun <A : ComponentActivity> AndroidComposeTestRule<*, A>.pressHardwareKey(
    keyCode: Int,
    repeatCount: Int = 0,
) {
    runOnUiThread { activity.dispatchKey(keyCode, repeatCount) }
    waitForIdle()
}

/**
 * A *held* key as Android actually delivers one: the initial press, then key-downs
 * whose `repeatCount` climbs from 1, then the key-up.
 *
 * `pressHardwareKey(key, 3)` is not this — it is a single repeat event with no
 * initial press, which is the shape Compose's own `performKeyInput` cannot produce
 * and the reason this app's action keys needed `isInitialPress` guards.
 *
 * Each event gets its own idle, because on a device each one is its own main-loop
 * message: a list that re-reads its selection per event must see the selection the
 * previous event set, and dispatching the whole stream in one block would hide that.
 */
fun <A : ComponentActivity> AndroidComposeTestRule<*, A>.holdHardwareKey(
    keyCode: Int,
    repeats: Int,
) {
    val downTime = SystemClock.uptimeMillis()
    for (repeat in 0..repeats) {
        runOnUiThread {
            activity.dispatchKeyEvent(
                KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, repeat),
            )
        }
        waitForIdle()
    }
    runOnUiThread {
        activity.dispatchKeyEvent(
            KeyEvent(downTime, downTime, KeyEvent.ACTION_UP, keyCode, repeats),
        )
    }
    waitForIdle()
}
