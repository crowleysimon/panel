package com.crowleysimon.panel.ui.screens.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.key.UNSET_KEY_CODE
import com.crowleysimon.panel.settings.GrantStatus
import com.crowleysimon.panel.settings.PermissionChecker
import com.crowleysimon.panel.settings.SettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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

    fun refreshGrants() {
        _grants.value = checker.check()
    }
}
