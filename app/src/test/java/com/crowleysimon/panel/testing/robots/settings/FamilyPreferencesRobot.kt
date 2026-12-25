package com.crowleysimon.panel.testing.robots.settings

import android.os.Looper
import android.view.KeyEvent
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import org.robolectric.Shadows.shadowOf

/** The Settings-facing half of the real family preferences/provider flow. */
class FamilyPreferencesRobot(
    activityDriver: PanelActivityRobot,
) : SettingsActivityRobot(activityDriver) {

    /** Leaves Setup through the back dispatcher, yields, then opens Settings with `#`. */
    fun openSettings() {
        driver.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
        driver.hardwareKey(KeyEvent.KEYCODE_POUND)
        awaitSettingsFocus()
    }

    /** Delivers provider notifications without changing their real Looper scheduling. */
    fun pumpMainLooper() {
        runOnUiThread { shadowOf(Looper.getMainLooper()).idle() }
        waitForIdle()
    }
}
