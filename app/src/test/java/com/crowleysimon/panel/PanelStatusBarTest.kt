package com.crowleysimon.panel

import android.graphics.Color
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.testing.robots.notifications.PanelStatusBarRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The panel is edge-to-edge but keeps the status bar visible. Before this test's
 * fix `installImmersiveMode` hid the whole bar and never set the icon appearance,
 * so light screens showed white glyphs on the cream background and the clock
 * ghosted under the header. Now the status bar stays requested visible, its icons
 * turn dark only in light mode, and PanelRoot's safeDrawing top inset keeps the
 * header below the bar.
 *
 * Falsified by hiding the status bar again or by leaving the appearance flag at
 * its default: the light case then reports light glyphs and/or a hidden bar.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(
    application = HiltTestApplication::class,
    sdk = [34],
    qualifiers = "w360dp-h800dp-notnight",
)
class PanelStatusBarTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val screen = ScreenTestHarness()

    private val statusBar = PanelStatusBarRobot(screen)

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun theStatusBarFollowsTheThemeAndTheHeaderClearsItsInset() {
        statusBar.assertTheHeaderClearsAVisibleStatusBar()

        // ThemeMode LIGHT (and SYSTEM resolving light) is a notnight configuration.
        val light = statusBar.windowPolicy()
        assertTrue(
            "light theme must request dark status-bar glyphs",
            light.lightGlyphs,
        )
        assertTrue(
            "the status bar must stay visible instead of being hidden",
            light.requestedVisible,
        )
        assertTrue(
            "the status bar must be transparent so the light panel canvas shows " +
                "through behind the dark glyphs (was ${light.statusBarColor})",
            light.statusBarColor == Color.TRANSPARENT,
        )

        // ThemeMode DARK (and SYSTEM resolving dark) is a night configuration.
        RuntimeEnvironment.setQualifiers("w360dp-h800dp-night")
        val dark = statusBar.windowPolicy()
        assertFalse(
            "dark theme must keep light status-bar glyphs",
            dark.lightGlyphs,
        )
        assertTrue(
            "the status bar must stay visible in dark theme too",
            dark.requestedVisible,
        )
        assertTrue(
            "the status bar must match the dark panel canvas instead of the " +
                "theme's opaque colour (was ${dark.statusBarColor})",
            dark.statusBarColor == Color.TRANSPARENT,
        )
    }
}
