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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Explicit outcomes let callers report failure without claiming a save was durable. */
sealed interface SettingsWriteResult {
    data object Saved : SettingsWriteResult
    data object SavedMirrorFailed : SettingsWriteResult
    data object Failed : SettingsWriteResult
}

@Singleton
class SettingsStore internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val familySnapshot: FamilyPreferencesSnapshot,
    private val mirrorDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        dataStore: DataStore<Preferences>,
        familySnapshot: FamilyPreferencesSnapshot,
    ) : this(dataStore, familySnapshot, Dispatchers.IO)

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

    suspend fun setConfiguredKeyCode(code: Int): SettingsWriteResult =
        if (edit { it[KEY_CONFIGURED] = code }) SettingsWriteResult.Saved else SettingsWriteResult.Failed

    suspend fun setHintBarStyle(style: HintBarStyle): SettingsWriteResult {
        if (!edit { it[KEY_HINT_BAR_STYLE] = style.name }) return SettingsWriteResult.Failed
        return mirrorResult { familySnapshot.updateHintBarStyle(style) }
    }

    suspend fun setThemeMode(mode: ThemeMode): SettingsWriteResult {
        if (!edit { it[KEY_THEME_MODE] = mode.name }) return SettingsWriteResult.Failed
        return mirrorResult { familySnapshot.updateThemeMode(mode) }
    }

    suspend fun syncFamilySnapshot(): Boolean = withContext(mirrorDispatcher) {
        val theme = themeMode.first()
        val hint = hintBarStyle.first()
        mirrorWrite { familySnapshot.sync(theme, hint) }
    }

    private fun safeData(): Flow<Preferences> = dataStore.data.catch { throwable ->
        if (throwable is IOException) emit(emptyPreferences()) else throw throwable
    }

    /** Cancellation stays cancellation; expected storage errors become a handleable outcome. */
    private suspend fun edit(block: (MutablePreferences) -> Unit): Boolean = try {
        dataStore.edit(block)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    private suspend fun mirrorResult(write: () -> Boolean): SettingsWriteResult =
        withContext(mirrorDispatcher) {
            if (mirrorWrite(write)) SettingsWriteResult.Saved else SettingsWriteResult.SavedMirrorFailed
        }

    private fun mirrorWrite(write: () -> Boolean): Boolean = try {
        write()
    } catch (e: Exception) {
        false
    }

    companion object {
        private val KEY_CONFIGURED = intPreferencesKey("configuredKeyCode")
        private val KEY_HINT_BAR_STYLE = stringPreferencesKey("hintBarStyle")
        private val KEY_THEME_MODE = stringPreferencesKey("themeMode")
    }
}
