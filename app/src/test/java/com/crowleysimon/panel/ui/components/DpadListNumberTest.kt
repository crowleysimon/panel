package com.crowleysimon.panel.ui.components

import androidx.compose.ui.input.key.Key
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.testing.robots.screen.DpadFocusRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DpadListNumberTest {
    @get:Rule
    val harness = ScreenTestHarness()
    private val list = DpadFocusRobot(harness)

    @Test
    fun `number keys confirm only the numbered items`() {
        val confirmed = mutableListOf<String>()
        list.showNumbers(onConfirm = { confirmed += it })
        list.pressedKey(Key.One)
        list.pressedKey(Key.Two)
        list.pressedKey(Key.Three)
        assertEquals(listOf("one", "two"), confirmed)
    }
}
