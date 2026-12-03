package com.crowleysimon.panel.settings

import android.app.UiModeManager

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    fun toUiNightMode(): Int = when (this) {
        SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
        LIGHT -> UiModeManager.MODE_NIGHT_NO
        DARK -> UiModeManager.MODE_NIGHT_YES
    }
}
