package com.crowleysimon.panel.ui.nav

import com.crowleysimon.panel.key.KeyLearningState

enum class HardwareKey { Call, Star, Pound }

class AppController(
    private val navigator: Navigator,
    private val flipRoot: () -> Unit,
) {
    var hardwareShortcutsEnabled: Boolean = true
    private var keyOverrideOwner: Any? = null
    private var keyOverride: ((HardwareKey) -> Boolean)? = null

    fun setKeyOverride(owner: Any, handler: (HardwareKey) -> Boolean) {
        keyOverrideOwner = owner
        keyOverride = handler
    }

    fun clearKeyOverride(owner: Any) {
        if (keyOverrideOwner === owner) {
            keyOverrideOwner = null
            keyOverride = null
        }
    }

    fun handleKey(key: HardwareKey): Boolean {
        if (!hardwareShortcutsEnabled) return false
        // Learning gate at the single choke point: while the user is capturing the
        // panel key, global shortcuts must not also fire (spec §4).
        if (KeyLearningState.learning.value) return false
        if (keyOverride?.invoke(key) == true) return true
        return when (key) {
            // Panel key map (family §1): Call = primary global = other root page;
            // # = secondary global = Settings toggle; * = unassigned (recorded here
            // and in the README design notes rather than left blank).
            HardwareKey.Call -> {
                navigator.popToRoot()
                flipRoot()
                true
            }

            HardwareKey.Pound -> {
                if (navigator.current == Screen.Settings) {
                    navigator.pop()
                } else {
                    navigator.popToRoot()
                    navigator.push(Screen.Settings)
                }
                true
            }

            HardwareKey.Star -> false
        }
    }
}
