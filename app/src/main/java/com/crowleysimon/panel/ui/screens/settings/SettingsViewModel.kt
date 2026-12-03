package com.crowleysimon.panel.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.panel.settings.HintBarStyle
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsStore,
) : ViewModel() {
    val themeMode: StateFlow<ThemeMode> = settings.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val hintBarStyle: StateFlow<HintBarStyle> = settings.hintBarStyle
        .stateIn(viewModelScope, SharingStarted.Eagerly, HintBarStyle.DEFAULT)

    fun cycleTheme(direction: Int = 1) {
        viewModelScope.launch {
            settings.setThemeMode(neighbour(ThemeMode.entries.toList(), themeMode.value, direction))
        }
    }

    fun cycleHintBarStyle(direction: Int = 1) {
        viewModelScope.launch {
            settings.setHintBarStyle(
                neighbour(HintBarStyle.entries.toList(), hintBarStyle.value, direction),
            )
        }
    }

    private fun <T> neighbour(values: List<T>, current: T, direction: Int): T {
        val index = values.indexOf(current).coerceAtLeast(0)
        val step = if (direction < 0) -1 else 1
        return values[(index + step + values.size) % values.size]
    }
}
