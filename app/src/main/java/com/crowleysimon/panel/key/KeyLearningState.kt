package com.crowleysimon.panel.key

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Ephemeral key-learning session shared between the setup UI and the
 * accessibility service (same process). The persisted keycode lives in
 * [com.crowleysimon.panel.settings.SettingsStore] instead — family
 * RefreshState-style observable singleton for cross-component session state.
 */
object KeyLearningState {
    private val _learning = MutableStateFlow(false)
    val learning: StateFlow<Boolean> = _learning

    private val _recorded = MutableStateFlow<Int?>(null)
    val recorded: StateFlow<Int?> = _recorded.asStateFlow()

    fun startLearning() {
        _recorded.value = null
        _learning.value = true
    }

    fun stopLearning() {
        _learning.value = false
    }

    fun record(keyCode: Int) {
        if (_learning.value) _recorded.value = keyCode
    }
}
