package com.crowleysimon.panel.testing.robots.onboarding

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.crowleysimon.panel.setup.SetupUiState
import com.crowleysimon.panel.testing.nextStartedIntent
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.ScreenRobot
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.ui.screens.setup.SetupContent
import org.junit.Assert.assertTrue

class SetupContentRobot(
    harness: ScreenTestHarness,
) : ScreenRobot<ScreenTestHarness>(harness) {
    fun show(
        state: SetupUiState,
        selectedIndex: Int = 0,
        onActivate: (Int) -> Unit = {},
    ) {
        driver.setContent {
            MaterialTheme {
                SetupContent(
                    grants = state.grants,
                    learningActive = state.learningActive,
                    learnedKey = state.learnedKey,
                    savedKey = state.savedKey,
                    selectedIndex = selectedIndex,
                    onSelectedIndexChange = {},
                    onActivate = onActivate,
                )
            }
        }
    }

    fun showKeyState(state: State<SetupUiState>) {
        driver.setContent {
            MaterialTheme {
                SetupContent(
                    grants = state.value.grants,
                    learningActive = state.value.learningActive,
                    learnedKey = state.value.learnedKey,
                    savedKey = state.value.savedKey,
                    selectedIndex = 0,
                    onSelectedIndexChange = {},
                    onActivate = {},
                )
            }
        }
    }

    fun showWeightedContent(state: SetupUiState) {
        driver.setContent {
            MaterialTheme {
                Column(modifier = Modifier.fillMaxSize()) {
                    SetupContent(
                        grants = state.grants,
                        learningActive = state.learningActive,
                        learnedKey = state.learnedKey,
                        savedKey = state.savedKey,
                        selectedIndex = 0,
                        onSelectedIndexChange = {},
                        onActivate = {},
                        modifier = Modifier.weight(1f),
                    )
                    Text("bar", modifier = Modifier.testTag("bar"))
                }
            }
        }
    }

    fun assertTextCount(text: String, count: Int) = driver.withCompose {
        onAllNodesWithText(text).assertCountEquals(count)
    }

    fun assertText(text: String, substring: Boolean = false) = driver.withCompose {
        onNodeWithText(text, substring = substring).assertIsDisplayed()
    }

    fun assertAbsent(text: String, substring: Boolean = false) = driver.withCompose {
        onNodeWithText(text, substring = substring).assertDoesNotExist()
    }

    fun activateRow(index: Int) = clickTag("setup_row_$index")

    fun pressCenter() = pressedKey(Key.DirectionCenter)

    fun assertFollowingBarPinnedToRootBottom() {
        val gap = driver.withCompose {
            onRoot().getBoundsInRoot().bottom - onNodeWithTag("bar").getBoundsInRoot().bottom
        }
        assertTrue("the bar must pin to the root bottom (gap=$gap)", gap < 8.dp)
    }
}

class SetupGrantsRobot(
    private val activity: PanelActivityRobot,
) : ScreenRobot<PanelActivityRobot>(activity) {
    fun focusRow(index: Int) {
        activity.awaitListFocus("setup_row_0")
        repeat(index) { activity.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        // `awaitListFocus` only proves the list is live; assert which row is
        // selected, which is what the row-N tests depend on.
        assertTagSelected("setup_row_$index")
    }

    fun awaitInitialRow() = activity.awaitListFocus("setup_row_0")

    fun activateFocusedRow() = activity.hardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

    fun activateFirstRowByDigit() = activity.hardwareKey(KeyEvent.KEYCODE_1)

    fun activatePanelButtonRowByDigit() = activity.hardwareKey(KeyEvent.KEYCODE_5)

    fun nextIntent(): Intent? {
        var started: Intent? = null
        runOnUiThread { started = activity.activity.nextStartedIntent() }
        return started
    }

    fun recreateFromActivityAndWait() {
        activity.onActivity { it.recreate() }
        waitForIdle()
    }

    fun moveToCreatedAndWait() {
        activity.moveActivityTo(Lifecycle.State.CREATED)
        waitForIdle()
    }
}
