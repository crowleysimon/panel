package com.crowleysimon.panel.benchmark

import android.view.KeyEvent
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    // Startup-profile rules: only the panel's entry path, so R8/D8 can lay out
    // the primary dex around what actually runs at cold start on the F25.
    @Test
    fun startupProfile() {
        rule.collect(
            packageName = "com.crowleysimon.panel",
            includeInStartupProfile = true,
        ) {
            startActivityAndWait()
        }
    }

    // Baseline-profile rules: notifications list walk, then the quick-settings
    // page (`#` opens/closes Settings).
    @Test
    fun baselineProfile() {
        rule.collect(packageName = "com.crowleysimon.panel") {
            startActivityAndWait()
            device.waitForIdle()
            repeat(8) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_DOWN) }
            repeat(8) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_UP) }
            device.pressKeyCode(KeyEvent.KEYCODE_POUND)
            device.waitForIdle()
            repeat(4) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_DOWN) }
            repeat(4) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_UP) }
            device.pressKeyCode(KeyEvent.KEYCODE_POUND)
        }
    }
}
