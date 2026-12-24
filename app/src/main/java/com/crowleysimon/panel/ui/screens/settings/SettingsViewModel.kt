package com.crowleysimon.panel.ui.screens.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.HintBarStyle
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.SettingsWriteResult
import com.crowleysimon.panel.settings.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Lossless per-setting intent with immediate UI updates and serial persistence. */
internal class QueuedSetting<T>(
    scope: CoroutineScope,
    source: Flow<T>,
    default: T,
    private val persist: suspend (T) -> SettingsWriteResult,
    private val onResult: (SettingsWriteResult) -> Unit,
) {
    private data class Change<T>(val generation: Int, val value: T)

    private val _value = MutableStateFlow(default)
    val value: StateFlow<T> = _value.asStateFlow()
    private val changes = Channel<Change<T>>(Channel.UNLIMITED)
    private var generation = 0
    private var pending = 0
    private var persisted = default
    private val _writesPending = MutableStateFlow(false)
    val writesPending: StateFlow<Boolean> = _writesPending.asStateFlow()

    init {
        scope.launch {
            source.collect { incoming ->
                persisted = incoming
                // Intermediate writes belong to this queue. Once idle, a sibling or another
                // process is authoritative again.
                if (pending == 0) _value.value = incoming
            }
        }
        scope.launch {
            for (change in changes) {
                val result = persist(change.value)
                pending--
                if (change.generation == generation) {
                    onResult(result)
                    if (result == SettingsWriteResult.Failed) {
                        // A successful earlier write need not have emitted yet (and a sibling
                        // may have written too). Read the durable value instead of rolling
                        // back to a stale copy cached before these writes started.
                        persisted = source.first()
                        _value.value = persisted
                    }
                }
                if (pending == 0) _writesPending.value = false
            }
        }
    }

    /** Called on the main/UI thread, so no input computes against a stale stored value. */
    fun update(transform: (T) -> T) {
        generation++
        pending++
        _writesPending.value = true
        _value.value = transform(_value.value)
        check(changes.trySend(Change(generation, _value.value)).isSuccess)
    }
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    settings: SettingsStore,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val themeError = savedStateHandle.getStateFlow<Int?>(THEME_ERROR_KEY, null)
    private val hintError = savedStateHandle.getStateFlow<Int?>(HINT_ERROR_KEY, null)
    val saveError: StateFlow<Int?> = combine(themeError, hintError) { theme, hint ->
        theme ?: hint
    }.stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

    private val themeUpdates = QueuedSetting(
        scope = viewModelScope,
        source = settings.themeMode,
        default = ThemeMode.SYSTEM,
        persist = settings::setThemeMode,
        onResult = { savedStateHandle[THEME_ERROR_KEY] = messageFor(it) },
    )
    val themeMode: StateFlow<ThemeMode> = themeUpdates.value
    val themeWritesPending: StateFlow<Boolean> = themeUpdates.writesPending

    private val hintUpdates = QueuedSetting(
        scope = viewModelScope,
        source = settings.hintBarStyle,
        default = HintBarStyle.DEFAULT,
        persist = settings::setHintBarStyle,
        onResult = { savedStateHandle[HINT_ERROR_KEY] = messageFor(it) },
    )
    val hintBarStyle: StateFlow<HintBarStyle> = hintUpdates.value

    fun cycleTheme(direction: Int = 1) {
        themeUpdates.update { neighbour(ThemeMode.entries.toList(), it, direction) }
    }

    fun cycleHintBarStyle(direction: Int = 1) {
        hintUpdates.update { neighbour(HintBarStyle.entries.toList(), it, direction) }
    }

    private fun messageFor(result: SettingsWriteResult): Int? = when (result) {
        SettingsWriteResult.Saved -> null
        SettingsWriteResult.SavedMirrorFailed -> R.string.msg_family_mirror_failed
        SettingsWriteResult.Failed -> R.string.msg_setting_save_failed
    }

    fun dismissSaveError() {
        savedStateHandle[THEME_ERROR_KEY] = null
        savedStateHandle[HINT_ERROR_KEY] = null
    }

    internal fun <T> neighbour(values: List<T>, current: T, direction: Int): T {
        val index = values.indexOf(current).coerceAtLeast(0)
        val step = if (direction < 0) -1 else 1
        return values[(index + step + values.size) % values.size]
    }

    private companion object {
        const val THEME_ERROR_KEY = "settings.themeSaveError"
        const val HINT_ERROR_KEY = "settings.hintSaveError"
    }
}
