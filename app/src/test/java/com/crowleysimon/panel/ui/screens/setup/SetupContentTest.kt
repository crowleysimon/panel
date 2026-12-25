package com.crowleysimon.panel.ui.screens.setup

import android.view.KeyEvent
import androidx.compose.runtime.mutableStateOf
import com.crowleysimon.panel.settings.GrantStatus
import com.crowleysimon.panel.setup.SetupUiState
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.testing.robots.onboarding.SetupContentRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SetupContentTest {

    @get:Rule
    val composeRule = ScreenTestHarness()

    private val setup = SetupContentRobot(composeRule)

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

    @Test
    fun allGrantsShowPendingWhenNothingIsGranted() {
        setup.show(state())
        setup.assertTextCount("Pending", 4)
    }

    @Test
    fun grantedRowsShowGrantedAndNumberedTitles() {
        setup.show(state(notification = true, dnd = true, write = true, accessibility = true))
        setup.assertTextCount("Granted", 4)
        setup.assertText("1 Notification access")
        setup.assertText("5 Panel button")
    }

    @Test
    fun unsetKeyRowAsksForAccessibilityUntilItIsGranted() {
        setup.show(state(accessibility = false))
        setup.assertText("Turn on accessibility to set")
        setup.assertTextCount("Not set — press to learn", 0)
    }

    @Test
    fun unsetKeyRowOffersLearningOnceAccessibilityIsGranted() {
        setup.show(state(accessibility = true))
        setup.assertText("Not set — press to learn")
        setup.assertTextCount("Turn on accessibility to set", 0)
    }

    @Test
    fun activatingARowReportsItsIndex() {
        var activated: Int? = null
        setup.show(state(), onActivate = { activated = it })
        setup.activateRow(2)
        assertEquals(2, activated)
    }

    @Test
    fun learningRowPromptsForKeyAndShowsFallback() {
        setup.show(state(accessibility = true, learning = true))
        setup.assertText("Press the button above the call key…", substring = true)
        setup.assertText("Key Mapper", substring = true)
    }

    @Test
    fun theKeyRowShowsPlainLanguageNamesInsteadOfKeycodeConstants() {
        val s = mutableStateOf(
            state(accessibility = true, learning = true, learnedKey = KeyEvent.KEYCODE_ENTER),
        )
        setup.showKeyState(s)

        setup.assertText("Found Enter — press to save")
        setup.assertAbsent("KEYCODE_", substring = true)

        s.value = state(accessibility = true, savedKey = KeyEvent.KEYCODE_VOLUME_UP)
        setup.assertText("Saved: Volume up")
        setup.assertAbsent("KEYCODE_", substring = true)

        s.value = state(accessibility = true, savedKey = KeyEvent.KEYCODE_HEADSETHOOK)
        setup.assertText("Saved: Headset button")
        setup.assertAbsent("KEYCODE_", substring = true)
    }

    @Test
    fun anUnmappedKeyFallsBackToAReadableName() {
        setup.show(state(accessibility = true, learning = true, learnedKey = KeyEvent.KEYCODE_F1))
        setup.assertText("Found Key 131 — press to save")
        setup.assertAbsent("KEYCODE_", substring = true)
    }

    @Test
    fun centerKeyActivatesTheSelectedRow() {
        var activated: Int? = null
        setup.show(state(), onActivate = { activated = it })
        setup.pressCenter()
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
        setup.showWeightedContent(s)
        setup.assertFollowingBarPinnedToRootBottom()
    }
}
