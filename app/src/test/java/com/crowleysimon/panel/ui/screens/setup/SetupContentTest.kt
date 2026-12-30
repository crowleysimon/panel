package com.crowleysimon.panel.ui.screens.setup

import android.view.KeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.crowleysimon.panel.settings.GrantStatus
import com.crowleysimon.panel.setup.SetupUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SetupContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun state(
        notification: Boolean = false,
        dnd: Boolean = false,
        write: Boolean = false,
        accessibility: Boolean = false,
        learning: Boolean = false,
        learnedKey: Int? = null,
        savedKey: Int = -1,
    ) = SetupUiState(
        grants = GrantStatus(notification, dnd, write, accessibility),
        learningActive = learning,
        learnedKey = learnedKey,
        savedKey = savedKey,
    )

    private fun content(
        s: SetupUiState = state(),
        selectedIndex: Int = 0,
        onActivate: (Int) -> Unit = {},
    ) {
        composeRule.setContent {
            MaterialTheme {
                SetupContent(
                    grants = s.grants,
                    learningActive = s.learningActive,
                    learnedKey = s.learnedKey,
                    savedKey = s.savedKey,
                    selectedIndex = selectedIndex,
                    onSelectedIndexChange = {},
                    onActivate = onActivate,
                )
            }
        }
    }

    @Test
    fun allGrantsShowPendingWhenNothingIsGranted() {
        content()
        composeRule.onAllNodesWithText("Pending").assertCountEquals(4)
    }

    @Test
    fun grantedRowsShowGrantedAndNumberedTitles() {
        content(state(notification = true, dnd = true, write = true, accessibility = true))
        composeRule.onAllNodesWithText("Granted").assertCountEquals(4)
        composeRule.onNodeWithText("1 Notification access").assertIsDisplayed()
        composeRule.onNodeWithText("5 Panel button").assertIsDisplayed()
    }

    @Test
    fun unsetKeyRowAsksForAccessibilityUntilItIsGranted() {
        content(state(accessibility = false))
        composeRule.onNodeWithText("Turn on accessibility to set").assertIsDisplayed()
        composeRule.onAllNodesWithText("Not set — press to learn").assertCountEquals(0)
    }

    @Test
    fun unsetKeyRowOffersLearningOnceAccessibilityIsGranted() {
        content(state(accessibility = true))
        composeRule.onNodeWithText("Not set — press to learn").assertIsDisplayed()
        composeRule.onAllNodesWithText("Turn on accessibility to set").assertCountEquals(0)
    }

    @Test
    fun activatingARowReportsItsIndex() {
        var activated: Int? = null
        content(onActivate = { activated = it })
        composeRule.onNodeWithTag("setup_row_2").performClick()
        assertEquals(2, activated)
    }

    @Test
    fun learningRowPromptsForKeyAndShowsFallback() {
        content(state(accessibility = true, learning = true))
        composeRule.onNodeWithText("Press the button above the call key…", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("Key Mapper", substring = true).assertIsDisplayed()
    }

    @Test
    fun theKeyRowShowsPlainLanguageNamesInsteadOfKeycodeConstants() {
        var s by mutableStateOf(
            state(accessibility = true, learning = true, learnedKey = KeyEvent.KEYCODE_ENTER),
        )
        composeRule.setContent {
            MaterialTheme {
                SetupContent(
                    grants = s.grants,
                    learningActive = s.learningActive,
                    learnedKey = s.learnedKey,
                    savedKey = s.savedKey,
                    selectedIndex = 0,
                    onSelectedIndexChange = {},
                    onActivate = {},
                )
            }
        }

        composeRule.onNodeWithText("Found Enter — press to save").assertIsDisplayed()
        composeRule.onNodeWithText("KEYCODE_", substring = true).assertDoesNotExist()

        s = state(accessibility = true, savedKey = KeyEvent.KEYCODE_VOLUME_UP)
        composeRule.onNodeWithText("Saved: Volume up").assertIsDisplayed()
        composeRule.onNodeWithText("KEYCODE_", substring = true).assertDoesNotExist()

        s = state(accessibility = true, savedKey = KeyEvent.KEYCODE_HEADSETHOOK)
        composeRule.onNodeWithText("Saved: Headset button").assertIsDisplayed()
        composeRule.onNodeWithText("KEYCODE_", substring = true).assertDoesNotExist()
    }

    @Test
    fun anUnmappedKeyFallsBackToAReadableName() {
        content(state(accessibility = true, learning = true, learnedKey = KeyEvent.KEYCODE_F1))
        composeRule.onNodeWithText("Found Key 131 — press to save").assertIsDisplayed()
        composeRule.onNodeWithText("KEYCODE_", substring = true).assertDoesNotExist()
    }

    @Test
    fun centerKeyActivatesTheSelectedRow() {
        var activated: Int? = null
        content(onActivate = { activated = it })
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        assertEquals(0, activated)
    }

    /**
     * Same contract as the settings content: the screen hands this content
     * `Modifier.weight(1f)` so the HintBar below pins to the bottom; dropping
     * the modifier leaves the bar floating (Qin F22Pro, 2026-10-04).
     */
    @Test
    fun theContentFillsItsWeightedSlotSoAFollowingBarPinsToTheBottom() {
        val s = state()
        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.fillMaxSize()) {
                    SetupContent(
                        grants = s.grants,
                        learningActive = s.learningActive,
                        learnedKey = s.learnedKey,
                        savedKey = s.savedKey,
                        selectedIndex = 0,
                        onSelectedIndexChange = {},
                        onActivate = {},
                        modifier = Modifier.weight(1f),
                    )
                    Text("bar", modifier = Modifier.testTag("bar"))
                }
            }
        }
        val gap = composeRule.onRoot().getBoundsInRoot().bottom -
            composeRule.onNodeWithTag("bar").getBoundsInRoot().bottom
        assertTrue("the bar must pin to the root bottom (gap=$gap)", gap < 8.dp)
    }
}
