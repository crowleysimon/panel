package com.crowleysimon.panel.ui

import com.crowleysimon.panel.R
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.testing.robots.screen.PanelHintBarRobot
import com.crowleysimon.panel.ui.nav.Navigator
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Edge-to-edge defect: the hint bar's rounded box sat above the navigation-bar
 * inset and the screen background showed through the strip below it. The root
 * now leaves the bottom inset to the hint bar, whose background owns it, so its
 * colour reaches the bottom of the screen.
 *
 * Falsified by padding the root's bottom again (or dropping the bar's inset
 * padding): the bottom row then renders the screen background and the colour
 * comparison fails.
 *
 * The insets are injected with `DeviceConfigurationOverride.WindowInsets`
 * because Robolectric windows have no system bars; the assertion samples the
 * real rendering, so it needs native graphics.
 *
 * Harness (a): the real root (`PanelRoot`) with plain arguments—the initial
 * Panel screen needs no Hilt. The Activity's Surface wrapper is reproduced so
 * the sampled screen colour is the production one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HintBarEdgeToEdgeTest {
    @get:Rule
    val harness = ScreenTestHarness()
    private val hintBar = PanelHintBarRobot(harness)

    @Test
    fun theHintBarBackgroundReachesTheBottomOfTheScreen() {
        val navBarPx = 96
        hintBar.show(
            navigator = Navigator(),
            item = NotificationItem(
                key = "a",
                appName = "TestApp",
                icon = null,
                title = "Alpha",
                body = "body-a",
                postTime = 1_700_000_000_000L,
            ),
            navBarPx = navBarPx,
        )
        hintBar.awaitAnyText(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            .getString(R.string.key_call), timeoutMillis = 5_000)
        hintBar.assertColourExtendsThrough(navBarPx)
    }
}
