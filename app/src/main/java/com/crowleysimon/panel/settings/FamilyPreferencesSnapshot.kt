package com.crowleysimon.panel.settings

import android.content.Context
import android.content.SharedPreferences
import com.crowleysimon.family.ui.prefs.FamilyPreferencesContract
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

internal const val FAMILY_PREFS_SNAPSHOT_NAME = "family_prefs_snapshot"

/** Synchronous provider mirror; callers know the actual disk-commit result. */
interface FamilyPreferencesSnapshot {
    fun updateThemeMode(mode: ThemeMode): Boolean
    fun updateHintBarStyle(style: HintBarStyle): Boolean
    fun sync(themeMode: ThemeMode, hintBarStyle: HintBarStyle): Boolean

    data object NoOp : FamilyPreferencesSnapshot {
        override fun updateThemeMode(mode: ThemeMode) = true
        override fun updateHintBarStyle(style: HintBarStyle) = true
        override fun sync(themeMode: ThemeMode, hintBarStyle: HintBarStyle) = true
    }
}

@Singleton
class AndroidFamilyPreferencesSnapshot @Inject constructor(
    @ApplicationContext private val context: Context,
) : FamilyPreferencesSnapshot {
    private val prefs
        get() = context.getSharedPreferences(FAMILY_PREFS_SNAPSHOT_NAME, Context.MODE_PRIVATE)

    override fun updateThemeMode(mode: ThemeMode): Boolean = write {
        putString(FamilyPreferencesContract.COL_THEME_MODE, mode.name)
    }

    override fun updateHintBarStyle(style: HintBarStyle): Boolean = write {
        putString(FamilyPreferencesContract.COL_HINT_BAR_STYLE, style.name)
    }

    override fun sync(themeMode: ThemeMode, hintBarStyle: HintBarStyle): Boolean =
        write {
            putString(FamilyPreferencesContract.COL_THEME_MODE, themeMode.name)
            putString(FamilyPreferencesContract.COL_HINT_BAR_STYLE, hintBarStyle.name)
        }

    /** No early nullable DataStore read can silently skip mirror healing. */
    private fun write(block: SharedPreferences.Editor.() -> Unit): Boolean {
        val saved = runCatching { prefs.edit().apply(block).commit() }.getOrDefault(false)
        if (saved) runCatching {
            context.contentResolver.notifyChange(FamilyPreferencesContract.CONTENT_URI, null)
        }
        return saved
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
