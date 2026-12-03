package com.crowleysimon.panel

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import com.crowleysimon.panel.key.KeyInterceptor
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [KeyInterceptorConfigTest] pins the manifest declarations, but a declaration is
 * parsed once and then kept: the 2026-10-04 device note records that after a
 * reinstall Android kept the previously parsed service info until the service was
 * re-enabled. A bound info without `FLAG_REQUEST_FILTER_KEY_EVENTS` never gets
 * `onKeyEvent`, and with the launcher alias hidden after onboarding the dead panel
 * button leaves no way in.
 *
 * These tests drive the framework's own connect callback through the real
 * [KeyInterceptor] so they pin the connect-time re-assert itself, not just which
 * service info the platform was handed. They deliberately use only APIs that
 * exist without the fix, so the suite still compiles when the fix is absent and
 * the covering test fails on its assertion instead of on a build error.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class KeyInterceptorServiceConnectedTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    /** The repair half: an info fed to the service without the request bit comes out with it. */
    @Test
    fun `a stale bound info that lacks the request bit is repaired at connect`() {
        val service = newInterceptor()
        // The post-reinstall case: the platform reuses a parsed info that lacks the
        // request flag until the service is re-enabled.
        service.setServiceInfo(
            AccessibilityServiceInfo().apply {
                flags = AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
            },
        )

        ON_SERVICE_CONNECTED.invoke(service)

        val applied = appliedInfo(service)
        assertNotNull("onServiceConnected must leave a service info applied", applied)
        val flags = applied?.flags ?: 0
        assertTrue(
            "the applied info must request filtering key events (flags=0x${flags.toString(16)})",
            flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS != 0,
        )
    }

    /** The other half: with nothing bound at all, connect still applies the request. */
    @Test
    fun `onServiceConnected applies an info that requests key filtering with none bound`() {
        val service = newInterceptor()

        ON_SERVICE_CONNECTED.invoke(service)

        val applied = appliedInfo(service)
        assertNotNull("onServiceConnected must apply a service info", applied)
        val flags = applied?.flags ?: 0
        assertTrue(
            "the applied info must request filtering key events (flags=0x${flags.toString(16)})",
            flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS != 0,
        )
    }

    /** The real service on the real Hilt graph, so a real connect callback can be driven. */
    private fun newInterceptor(): KeyInterceptor =
        Robolectric.buildService(KeyInterceptor::class.java).create().get()

    /**
     * What the service applied last. Robolectric has no system connection, so the
     * platform's [AccessibilityService.setServiceInfo] keeps the info locally and
     * [AccessibilityService.getServiceInfo] returns nothing; reading the local
     * copy is the only way to observe what a connect applied.
     */
    private fun appliedInfo(service: KeyInterceptor): AccessibilityServiceInfo? =
        SERVICE_INFO.get(service) as? AccessibilityServiceInfo

    private companion object {
        /**
         * The framework's own callback, invoked on the base class. Java reflection
         * dispatches it virtually, so it reaches [KeyInterceptor]'s override when
         * that exists and the framework's empty method when the fix is absent —
         * this file compiles either way.
         */
        val ON_SERVICE_CONNECTED = AccessibilityService::class.java
            .getDeclaredMethod("onServiceConnected")
            .apply { isAccessible = true }

        val SERVICE_INFO = AccessibilityService::class.java
            .getDeclaredField("mInfo")
            .apply { isAccessible = true }
    }
}
