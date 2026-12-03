package com.crowleysimon.panel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The panel draws its own headers; the Activity theme must not add an ActionBar
 * on top of them. Found on the Qin F22Pro (2026-10-04): `values-night` used
 * `DarkActionBar`, so dark mode grew a second "Settings" title band and lost
 * ~93 px of content height, while light mode was clean.
 */
@RunWith(RobolectricTestRunner::class)
class NightThemeTest {

    private fun assertNoActionBar() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val attrs = context.obtainStyledAttributes(
            null,
            intArrayOf(
                androidx.appcompat.R.attr.windowActionBar,
                androidx.appcompat.R.attr.windowNoTitle,
            ),
            android.R.attr.theme,
            R.style.Theme_Settings,
        )
        try {
            assertFalse("windowActionBar must be false", attrs.getBoolean(0, true))
            assertTrue("windowNoTitle must be true", attrs.getBoolean(1, false))
        } finally {
            attrs.recycle()
        }
    }

    @Test
    @Config(qualifiers = "night")
    fun theNightThemeHasNoActionBar() = assertNoActionBar()

    @Test
    @Config(qualifiers = "notnight")
    fun theDayThemeHasNoActionBar() = assertNoActionBar()
}
