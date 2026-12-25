package com.crowleysimon.panel.testing.robots.settings

import androidx.lifecycle.ViewModelProvider
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.ui.screens.settings.SettingsViewModel

/** Theme row operations for ordered DataStore, mirror, night-mode, and recreation checks. */
class ThemeWriteRecreationRobot(
    activityDriver: PanelActivityRobot,
) : SettingsActivityRobot(activityDriver) {

    fun openTheme() = openSettingsFromSetup()

    fun captureSettingsViewModel(): SettingsViewModel {
        lateinit var settingsViewModel: SettingsViewModel
        driver.onActivity {
            settingsViewModel = ViewModelProvider(it)[SettingsViewModel::class.java]
        }
        return settingsViewModel
    }
}
