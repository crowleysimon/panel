package com.crowleysimon.panel.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.crowleysimon.panel.key.UNSET_KEY_CODE
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Family settings pattern: one Flow + one setter per key, defaults in the companion. */
@Singleton
class SettingsStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val familySnapshot: FamilyPreferencesSnapshot,
) {
    constructor(dataStore: DataStore<Preferences>) : this(dataStore, FamilyPreferencesSnapshot.NoOp)

    val configuredKeyCode: Flow<Int> = safeData().map { it[KEY_CONFIGURED] ?: UNSET_KEY_CODE }

    val hintBarStyle: Flow<HintBarStyle> = safeData().map { prefs ->
        prefs[KEY_HINT_BAR_STYLE]
            ?.let { stored -> HintBarStyle.entries.firstOrNull { it.name == stored } }
            ?: HintBarStyle.DEFAULT
    }

    val themeMode: Flow<ThemeMode> = safeData().map { prefs ->
        prefs[KEY_THEME_MODE]
            ?.let { stored -> ThemeMode.entries.firstOrNull { it.name == stored } }
            ?: ThemeMode.SYSTEM
    }

    suspend fun setConfiguredKeyCode(code: Int) = edit { it[KEY_CONFIGURED] = code }

    suspend fun setHintBarStyle(style: HintBarStyle) {
        edit { it[KEY_HINT_BAR_STYLE] = style.name }
        familySnapshot.updateHintBarStyle(style)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        edit { it[KEY_THEME_MODE] = mode.name }
        familySnapshot.updateThemeMode(mode)
    }

    suspend fun syncFamilySnapshot() {
        familySnapshot.sync(
            themeMode = themeMode.first(),
            hintBarStyle = hintBarStyle.first(),
        )
    }

    private fun safeData(): Flow<Preferences> = dataStore.data.catch { throwable ->
        if (throwable is IOException) emit(emptyPreferences()) else throw throwable
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        dataStore.edit(block)
    }

    companion object {
        private val KEY_CONFIGURED = intPreferencesKey("configuredKeyCode")
        private val KEY_HINT_BAR_STYLE = stringPreferencesKey("hintBarStyle")
        private val KEY_THEME_MODE = stringPreferencesKey("themeMode")
    }
}
