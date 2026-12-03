package com.crowleysimon.panel.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.crowleysimon.family.ui.theme.FamilyAccent
import com.crowleysimon.family.ui.theme.FamilyTheme
import com.crowleysimon.family.ui.theme.familyDarkColorScheme
import com.crowleysimon.family.ui.theme.familyLightColorScheme

/** Cool Graphite accent palette from the family-ui 14-app hue map (§7). */
val SettingsAccent = FamilyAccent(
    lightPrimary = Color(0xFF4F5966),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFE2E6EC),
    lightOnPrimaryContainer = Color(0xFF1C2128),
    darkPrimary = Color(0xFFC0C7D1),
    darkOnPrimary = Color(0xFF14191F),
    darkPrimaryContainer = Color(0xFF2B323C),
    darkOnPrimaryContainer = Color(0xFFDFE4EA),
)

fun settingsColorScheme(darkTheme: Boolean): ColorScheme =
    if (darkTheme) familyDarkColorScheme(SettingsAccent) else familyLightColorScheme(SettingsAccent)

@Composable
fun SettingsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    FamilyTheme(
        accent = SettingsAccent,
        darkTheme = darkTheme,
        content = content,
    )
}
