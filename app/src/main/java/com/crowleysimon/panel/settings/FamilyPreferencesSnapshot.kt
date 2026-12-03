package com.crowleysimon.panel.settings

import android.content.Context
import androidx.core.content.edit
import com.crowleysimon.family.ui.prefs.FamilyPreferencesContract
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

internal const val FAMILY_PREFS_SNAPSHOT_NAME = "family_prefs_snapshot"

/**
 * Fast SharedPreferences mirror of the family-wide appearance settings so
 * [FamilyPreferencesProvider] can answer Binder queries synchronously without
 * blocking on DataStore I/O, and notify sibling apps whenever values change.
 */
interface FamilyPreferencesSnapshot {
    fun updateThemeMode(mode: ThemeMode)
    fun updateHintBarStyle(style: HintBarStyle)
    fun sync(themeMode: ThemeMode, hintBarStyle: HintBarStyle)

    data object NoOp : FamilyPreferencesSnapshot {
        override fun updateThemeMode(mode: ThemeMode) = Unit
        override fun updateHintBarStyle(style: HintBarStyle) = Unit
        override fun sync(themeMode: ThemeMode, hintBarStyle: HintBarStyle) = Unit
    }
}

@Singleton
class AndroidFamilyPreferencesSnapshot @Inject constructor(
    @ApplicationContext private val context: Context,
) : FamilyPreferencesSnapshot {

    private val prefs
        get() = context.getSharedPreferences(FAMILY_PREFS_SNAPSHOT_NAME, Context.MODE_PRIVATE)

    override fun updateThemeMode(mode: ThemeMode) {
        prefs.edit {
            putString(FamilyPreferencesContract.COL_THEME_MODE, mode.name)
        }
        notifyChanged()
    }

    override fun updateHintBarStyle(style: HintBarStyle) {
        prefs.edit {
            putString(FamilyPreferencesContract.COL_HINT_BAR_STYLE, style.name)
        }
        notifyChanged()
    }

    override fun sync(themeMode: ThemeMode, hintBarStyle: HintBarStyle) {
        val currentTheme = prefs.getString(FamilyPreferencesContract.COL_THEME_MODE, null)
        val currentHint = prefs.getString(FamilyPreferencesContract.COL_HINT_BAR_STYLE, null)
        if (currentTheme == themeMode.name && currentHint == hintBarStyle.name) return
        prefs.edit {
            putString(FamilyPreferencesContract.COL_THEME_MODE, themeMode.name)
            putString(FamilyPreferencesContract.COL_HINT_BAR_STYLE, hintBarStyle.name)
        }
        notifyChanged()
    }

    private fun notifyChanged() {
        runCatching {
            context.contentResolver.notifyChange(FamilyPreferencesContract.CONTENT_URI, null)
        }
    }
}

internal fun readFamilyPreferencesSnapshot(context: Context): Pair<String, String> {
    val prefs = context.getSharedPreferences(FAMILY_PREFS_SNAPSHOT_NAME, Context.MODE_PRIVATE)
    val theme = prefs.getString(FamilyPreferencesContract.COL_THEME_MODE, ThemeMode.SYSTEM.name)
        ?: ThemeMode.SYSTEM.name
    val hint = prefs.getString(FamilyPreferencesContract.COL_HINT_BAR_STYLE, HintBarStyle.DEFAULT.name)
        ?: HintBarStyle.DEFAULT.name
    return theme to hint
}
