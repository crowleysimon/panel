package com.crowleysimon.panel.ui.components

import androidx.compose.ui.input.key.Key
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.testing.robots.screen.DpadFocusRobot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DpadListWrapTest {
    @get:Rule
    val harness = ScreenTestHarness()
    private val list = DpadFocusRobot(harness)

    private fun setList(items: List<String>, wrapUp: Boolean = true, selectable: (String) -> Boolean = { true }) {
        list.showWrapping(items, wrapUp, selectable)
    }

    private fun press(key: Key) = list.pressedKey(key)

    @Test
    fun `down at the last row wraps to the first`() {
        setList(listOf("a", "b", "c"))
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        list.assertTextDisplayed("a focused")
    }

    @Test
    fun `up at the first row wraps to the last`() {
        setList(listOf("a", "b", "c"))
        press(Key.DirectionUp)
        list.assertTextDisplayed("c focused")
    }

    @Test
    fun `up at the first row does not wrap when wrapUp is false`() {
        setList(listOf("a", "b", "c"), wrapUp = false)
        press(Key.DirectionUp)
        list.assertTextDisplayed("a focused")
        list.assertTextAbsent("c focused")
    }

    @Test
    fun `down wraps past a non-selectable last row`() {
        setList(listOf("a", "b", "c"), selectable = { it != "c" })
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        list.assertTextDisplayed("a focused")
    }

    @Test
    fun `up wraps past a non-selectable first row`() {
        setList(listOf("a", "b", "c"), selectable = { it != "a" })
        press(Key.DirectionUp)
        list.assertTextDisplayed("c focused")
    }

    @Test
    fun `a single row list does not crash on wrap`() {
        setList(listOf("a"))
        press(Key.DirectionDown)
        press(Key.DirectionUp)
        list.assertTextDisplayed("a focused")
    }

    @Test
    fun `an empty list does not crash on wrap`() {
        setList(emptyList())
        press(Key.DirectionDown)
        press(Key.DirectionUp)
    }
}
