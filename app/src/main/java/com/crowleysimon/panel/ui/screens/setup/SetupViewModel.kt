package com.crowleysimon.panel.ui.screens.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.panel.R
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.key.UNSET_KEY_CODE
import com.crowleysimon.panel.settings.GrantStatus
import com.crowleysimon.panel.settings.PermissionChecker
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.SettingsWriteResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class SetupViewModel @Inject constructor(
    private val settings: SettingsStore,
    private val checker: PermissionChecker,
) : ViewModel() {
    private val _grants = MutableStateFlow(checker.check())
    val grants: StateFlow<GrantStatus> = _grants

    val configuredKeyCode: StateFlow<Int> = settings.configuredKeyCode
        .stateIn(viewModelScope, SharingStarted.Eagerly, UNSET_KEY_CODE)

    val learning: StateFlow<Boolean> = KeyLearningState.learning
    val learnedKey: StateFlow<Int?> = KeyLearningState.recorded

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()
    private val _saveError = MutableStateFlow<Int?>(null)
    val saveError: StateFlow<Int?> = _saveError.asStateFlow()

    fun refreshGrants() {
        _grants.value = checker.check()
    }

    fun startLearning() {
        _saveError.value = null
        KeyLearningState.startLearning()
    }

    /** End only the requested session. A best-effort write never becomes a false success. */
    fun stopLearning() {
        _saveError.value = null
        KeyLearningState.stopLearning()
    }

    fun saveLearning(keyCode: Int) {
        if (_saving.value) return
        _saving.value = true
        _saveError.value = null
        viewModelScope.launch {
            when (settings.setConfiguredKeyCode(keyCode)) {
                SettingsWriteResult.Saved -> KeyLearningState.stopLearning()
                SettingsWriteResult.Failed, SettingsWriteResult.SavedMirrorFailed ->
                    _saveError.value = R.string.msg_key_save_failed
            }
            _saving.value = false
        }
    }
}
