package com.crowleysimon.panel

import android.content.Context
import android.accessibilityservice.AccessibilityServiceInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser

/**
 * The panel button only works if the service both declares the capability and
 * requests the flag: `canRequestFilterKeyEvents` alone leaves
 * `FLAG_REQUEST_FILTER_KEY_EVENTS` unset, and the framework then never calls
 * `onKeyEvent` — so no key can ever be learned or trigger the panel.
 *
 * Found on the Qin F22Pro (2026-10-04): the key above Call emits KEYCODE_ENTER
 * and the presses reached the app UI, but the service never saw them. The
 * config asserted here is the whole fix; the device walk re-verifies the
 * behaviour.
 */
@RunWith(RobolectricTestRunner::class)
class KeyInterceptorConfigTest {

    @Test
    fun `the service requests key filtering as well as declaring the capability`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val androidNs = "http://schemas.android.com/apk/res/android"
        val parser = context.resources.getXml(R.xml.accessibility_service_config)

        var canRequest = false
        var accessibilityFlags: String? = null
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) {
                canRequest = parser.getAttributeBooleanValue(
                    androidNs,
                    "canRequestFilterKeyEvents",
                    false,
                )
                accessibilityFlags = parser.getAttributeValue(androidNs, "accessibilityFlags")
            }
        }
        parser.close()

        assertTrue("canRequestFilterKeyEvents must be declared", canRequest)
        // AAPT compiles the flag name to its numeric value (0x20), so compare
        // numbers, tolerating the symbolic form if parsing ever changes.
        val rawFlags = accessibilityFlags.orEmpty()
        val parsedFlags = when {
            rawFlags.startsWith("0x", ignoreCase = true) -> rawFlags.substring(2).toLong(16)
            rawFlags.isNotEmpty() && rawFlags.all(Char::isDigit) -> rawFlags.toLong()
            else -> rawFlags.split("|")
                .filter { it.trim() == "flagRequestFilterKeyEvents" }
                .map { AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS.toLong() }
                .sum()
        }
        assertTrue(
            "accessibilityFlags must request FLAG_REQUEST_FILTER_KEY_EVENTS (was: $rawFlags)",
            parsedFlags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS.toLong() != 0L,
        )
    }
}
