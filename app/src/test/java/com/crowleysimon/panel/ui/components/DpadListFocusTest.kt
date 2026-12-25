package com.crowleysimon.panel.ui.components

import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.testing.robots.screen.DpadFocusRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DpadListFocusTest {
    @get:Rule
    val harness = ScreenTestHarness()
    private val list = DpadFocusRobot(harness)

    @Test
    fun `the selected row is not drawn focused while the list is unfocused`() {
        list.show(FocusRequester(), autoFocus = false)
        list.assertTextAbsent("one focused")
        list.assertTextDisplayed("one")
    }

    @Test
    fun `the selected row is drawn focused once the list has focus`() {
        list.show(FocusRequester(), autoFocus = true)
        list.assertTextDisplayed("one focused")
    }

    @Test
    fun `a stale selected index does not crash on Up`() {
        var selected = 5
        list.showInitiallyStale(selected) { selected = it }
        list.pressedKey(Key.DirectionUp)
        list.runOnIdle { assertEquals(1, selected) }
    }
}
