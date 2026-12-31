package com.crowleysimon.panel.setup

import android.view.KeyEvent
import androidx.annotation.StringRes
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.GrantStatus
import com.crowleysimon.panel.settings.GrantTarget

const val SETUP_ROW_COUNT = 5

data class SetupUiState(
    val grants: GrantStatus,
    val learningActive: Boolean,
    val learnedKey: Int?,
    val savedKey: Int,
    val saveError: Int? = null,
)

sealed interface SetupOutcome {
    data class OpenGrant(val target: GrantTarget) : SetupOutcome
    data object StartLearning : SetupOutcome
    data class SaveLearning(val keyCode: Int) : SetupOutcome
    data object StopLearning : SetupOutcome
    data object None : SetupOutcome
}

/**
 * Resource ids for plain-language names of the buttons this hardware can emit.
 * The setup row is read by ordinary users, so neither the platform's KEYCODE_*
 * developer names nor English copy may be baked into Kotlin; composition resolves
 * these ids with `stringResource` so the labels stay translatable. Keys with no
 * dedicated label share the one translatable `key_unknown` fallback.
 */
@StringRes
fun keyLabelRes(keyCode: Int): Int = when (keyCode) {
    KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> R.string.key_enter
    KeyEvent.KEYCODE_DPAD_CENTER -> R.string.key_ok
    KeyEvent.KEYCODE_MENU -> R.string.key_menu
    KeyEvent.KEYCODE_VOLUME_UP -> R.string.key_volume_up
    KeyEvent.KEYCODE_VOLUME_DOWN -> R.string.key_volume_down
    KeyEvent.KEYCODE_VOLUME_MUTE -> R.string.key_volume_mute
    KeyEvent.KEYCODE_CAMERA -> R.string.key_camera
    KeyEvent.KEYCODE_HEADSETHOOK -> R.string.key_headset
    KeyEvent.KEYCODE_CALL -> R.string.key_call
    KeyEvent.KEYCODE_ENDCALL -> R.string.key_end_call
    KeyEvent.KEYCODE_HOME -> R.string.key_home
    KeyEvent.KEYCODE_BACK -> R.string.key_back
    KeyEvent.KEYCODE_POWER -> R.string.key_power
    KeyEvent.KEYCODE_STAR -> R.string.key_star
    KeyEvent.KEYCODE_POUND -> R.string.key_pound
    else -> R.string.key_unknown
}

/** Rows 0..3 are grants, row 4 is the button-learning row (spec §7). */
fun setupActivate(state: SetupUiState, row: Int): SetupOutcome {
    if (state.learningActive) {
        return if (state.learnedKey != null) {
            SetupOutcome.SaveLearning(state.learnedKey)
        } else {
            SetupOutcome.StopLearning
        }
    }
    return when (row) {
        0 -> SetupOutcome.OpenGrant(GrantTarget.NOTIFICATION_LISTENER)
        1 -> SetupOutcome.OpenGrant(GrantTarget.DND)
        2 -> SetupOutcome.OpenGrant(GrantTarget.WRITE_SETTINGS)
        3 -> SetupOutcome.OpenGrant(GrantTarget.ACCESSIBILITY)
        4 -> if (!state.grants.accessibilityEnabled) {
            SetupOutcome.OpenGrant(GrantTarget.ACCESSIBILITY)
        } else {
            SetupOutcome.StartLearning
        }
        else -> SetupOutcome.None
    }
}
