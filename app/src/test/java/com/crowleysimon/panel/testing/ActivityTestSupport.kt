package com.crowleysimon.panel.testing

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows.shadowOf

/**
 * Sends a key press through the REAL `Activity.dispatchKeyEvent` path.
 *
 * Returns whether the app CONSUMED the ACTION_DOWN, which is the family's
 * global-key contract: Call and the other global keys are consumed so the
 * platform never acts on them. Back is NOT in that set — PanelActivity has no
 * KEYCODE_BACK branch, so the event reaches the framework's own `onKeyDown`,
 * which claims it — which is why a test asserts Back's *consequence* rather than
 * a non-consumption. Ignoring the result is allowed, but a test that *claims*
 * consumption must assert it.
 */
fun Activity.dispatchKey(keyCode: Int, repeatCount: Int = 0): Boolean {
    val downTime = SystemClock.uptimeMillis()
    val consumed = dispatchKeyEvent(
        KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, repeatCount),
    )
    dispatchKeyEvent(KeyEvent(downTime, downTime, KeyEvent.ACTION_UP, keyCode, repeatCount))
    return consumed
}

/** The press must be consumed, so the platform does not act on it. */
fun assertConsumed(consumed: Boolean, what: String) {
    org.junit.Assert.assertTrue("$what must be consumed", consumed)
}

fun Activity.nextStartedIntent(): Intent? = shadowOf(this).nextStartedActivity

fun grantNotificationPermission() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
}

/** Holds or releases the real accessibility grant the setup checker reads. */
fun setAccessibilityGranted(granted: Boolean) {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val shadow = shadowOf(application.getSystemService(AccessibilityManager::class.java))
    if (!granted) {
        shadow.setEnabled(false)
        shadow.setEnabledAccessibilityServiceList(emptyList())
        return
    }

    val info = AccessibilityServiceInfo()
    AccessibilityServiceInfo::class.java
        .getMethod("setComponentName", ComponentName::class.java)
        .invoke(
            info,
            ComponentName(application.packageName, "com.crowleysimon.panel.key.KeyInterceptor"),
        )
    shadow.setEnabled(true)
    shadow.setEnabledAccessibilityServiceList(listOf(info))
}

/** Our jumps start via the application context, which ShadowActivity does not record. */
fun nextAppStartedIntent(): Intent? =
    shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
