package com.crowleysimon.panel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.activity.ListOverflowMarkerRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The short-screen discoverability contract: at the F25's 640x960 target
 * (320x480 dp at density 2), a list that continues past the fold advertises
 * how many rows remain, and the marker disappears once the last row is
 * reached. A five-row list (Panel setup) fits and must stay marker-free.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w320dp-h480dp-xhdpi")
class ListOverflowMarkerFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val panel = PanelActivityRobot()

    private val robot = ListOverflowMarkerRobot(panel)

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun string(id: Int): String =
        ApplicationProvider.getApplicationContext<Context>().getString(id)

    @Test
    fun quickSettingsShowsTheOverflowMarkerUntilTheLastRow() {
        leaveSetup()

        robot.openQuickSettings()

        robot.assertOverflowMarkerIsInformational()

        robot.walkToLastQuickSettingsRow()
    }

    @Test
    fun aFiveRowListThatFitsNeverShowsTheOverflowMarker() {
        robot.assertFiveRowSetupFitsWithoutMarker(string(R.string.title_setup))
    }

    private fun leaveSetup() {
        robot.leaveSetup(string(R.string.title_notifications))
    }
}
