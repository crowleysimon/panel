package com.crowleysimon.panel.key

import android.view.KeyEvent

const val UNSET_KEY_CODE = -1

sealed interface KeyDecision {
    data object Pass : KeyDecision
    data class Record(val keyCode: Int) : KeyDecision
    data object OpenPanel : KeyDecision
    data object Consume : KeyDecision
}

/**
 * Pure decision: record while learning (and never hijack the key),
 * open the panel on an exact configured match, otherwise pass through.
 * Navigation, OK, Back, Home and volume keep their normal UI meaning while learning:
 * OK is also how the captured key is saved, so it must not replace the capture.
 */
fun decideKey(keyCode: Int, configured: Int, learning: Boolean): KeyDecision = when {
    learning && isLearningControlKey(keyCode) -> KeyDecision.Pass
    learning -> KeyDecision.Record(keyCode)
    configured != UNSET_KEY_CODE && keyCode == configured -> KeyDecision.OpenPanel
    else -> KeyDecision.Pass
}

private fun isLearningControlKey(keyCode: Int): Boolean = when (keyCode) {
    KeyEvent.KEYCODE_DPAD_UP,
    KeyEvent.KEYCODE_DPAD_DOWN,
    KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_BACK,
    KeyEvent.KEYCODE_HOME,
    KeyEvent.KEYCODE_VOLUME_UP,
    KeyEvent.KEYCODE_VOLUME_DOWN,
    KeyEvent.KEYCODE_VOLUME_MUTE -> true

    else -> false
}

/**
 * Maps a full hardware event to a decision. The panel must open exactly once per
 * physical press: only the first key-down acts; repeats and the key-up of a key we
 * own are consumed silently; everything else passes through untouched.
 */
fun interceptKey(
    action: Int,
    repeatCount: Int,
    keyCode: Int,
    configured: Int,
    learning: Boolean,
): KeyDecision {
    val decision = decideKey(keyCode, configured, learning)
    return when {
        action == KeyEvent.ACTION_UP ->
            if (decision is KeyDecision.OpenPanel) KeyDecision.Consume else KeyDecision.Pass

        repeatCount > 0 ->
            if (decision is KeyDecision.OpenPanel) KeyDecision.Consume else KeyDecision.Pass

        else -> decision
    }
}
