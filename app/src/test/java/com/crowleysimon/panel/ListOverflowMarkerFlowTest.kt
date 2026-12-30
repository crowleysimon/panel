package com.crowleysimon.panel

import android.content.Context
import android.view.KeyEvent
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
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
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun string(id: Int): String =
        ApplicationProvider.getApplicationContext<Context>().getString(id)

    @Test
    fun quickSettingsShowsTheOverflowMarkerUntilTheLastRow() {
        leaveSetup()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_CALL)
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")

        composeRule.onNodeWithTag("list_overflow")
            .assertIsDisplayed()
            .assertTextContains("more", substring = true)
            .assertHasNoClickAction()

        repeat(8) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.onNodeWithTag("row_${RowIds.VOLUME_ALARM}").assertIsSelected()
        composeRule.onNodeWithTag("list_overflow").assertDoesNotExist()
    }

    @Test
    fun aFiveRowListThatFitsNeverShowsTheOverflowMarker() {
        composeRule.onAllNodesWithText(string(R.string.title_setup)).onFirst()
            .assertIsDisplayed()
        // The last of the five Setup rows is on screen, so this list really fits.
        composeRule.onNodeWithTag("setup_row_4").assertIsDisplayed()

        composeRule.onNodeWithTag("list_overflow").assertDoesNotExist()
    }

    private fun leaveSetup() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
    }
}
