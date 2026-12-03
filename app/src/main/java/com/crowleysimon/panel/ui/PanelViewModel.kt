package com.crowleysimon.panel.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.panel.state.PanelPage
import com.crowleysimon.panel.state.PanelStateMachine
import com.crowleysimon.panel.state.PanelUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class PanelViewModel @Inject constructor(
    private val clock: Clock,
) : ViewModel() {
    private val machine = PanelStateMachine()
    private val _state = MutableStateFlow(machine.state)
    val state: StateFlow<PanelUiState> = _state

    private val _now = MutableStateFlow(clock.millis())
    val now: StateFlow<Long> = _now

    init {
        viewModelScope.launch {
            while (true) {
                _now.value = clock.millis()
                delay(30_000)
            }
        }
    }

    private fun publish() {
        _state.value = machine.state
    }

    fun onCreate() { machine.onCreate(); publish() }

    /** Adopts the root page a saved session restores after recreation or process death (§2). */
    fun restorePage(page: PanelPage) { machine.restorePage(page); publish() }
    fun onNewIntent() { machine.onNewIntent(clock.millis()); publish() }
    fun flip() { machine.onNewIntent(clock.millis()); publish() }
    fun onPause() { machine.onPause(); publish() }
    fun onResume() { machine.onResume(); publish() }
    fun markOwnJump() { machine.markOwnJump(); publish() }
    fun clearOwnJump() { machine.clearOwnJump(); publish() }
}
