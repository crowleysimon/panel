package com.crowleysimon.panel.ui.nav

sealed interface Screen {
    data object Panel : Screen
    data object Settings : Screen
    data object Setup : Screen
}

/**
 * Stable key for per-entry saveable state (focus/selection memory), family §1.
 */
fun Screen.saveKey(): String = when (this) {
    Screen.Panel -> "panel"
    Screen.Settings -> "settings"
    Screen.Setup -> "setup"
}

/** Resolves a [saveKey] back to its screen; null when [key] names no screen. */
fun screenForKey(key: String): Screen? = when (key) {
    "panel" -> Screen.Panel
    "settings" -> Screen.Settings
    "setup" -> Screen.Setup
    else -> null
}
