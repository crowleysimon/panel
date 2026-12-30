package com.crowleysimon.panel.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.crowleysimon.family.ui.theme.FamilyAccent
import com.crowleysimon.family.ui.theme.FamilyTheme
import com.crowleysimon.family.ui.theme.familyDarkColorScheme
import com.crowleysimon.family.ui.theme.familyLightColorScheme

/** Cool Slate accent palette from the family-ui v2 14-app hue map (§4.2). */
val SettingsAccent = FamilyAccent(
    lightPrimary = Color(0xFF384B63),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFECF0F5),
    lightOnPrimaryContainer = Color(0xFF182230),
    darkPrimary = Color(0xFF9AB0CB),
    darkOnPrimary = Color(0xFF090E14),
    darkPrimaryContainer = Color(0xFF18202B),
    darkOnPrimaryContainer = Color(0xFFDDE6F2),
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
