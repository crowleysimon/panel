package com.crowleysimon.panel.ui.nav

import com.crowleysimon.panel.key.KeyLearningState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the shared hardware/hint action map (family §1) at its single choke point:
 * every hint lambda in every screen calls exactly these methods.
 */
class AppControllerTest {

    private val navigator = Navigator()
    private var flips = 0
    private val controller = AppController(navigator) { flips++ }

    @After
    fun resetLearning() {
        KeyLearningState.startLearning()
        KeyLearningState.stopLearning()
    }

    @Test
    fun `call pops pushes and flips the root`() {
        navigator.push(Screen.Settings)
        assertTrue(controller.handleKey(HardwareKey.Call))
        assertEquals(Screen.Panel, navigator.current)   // popToRoot
        assertEquals(1, flips)
    }

    @Test
    fun `pound from setup pushes settings`() {
        navigator.push(Screen.Setup)
        assertTrue(controller.handleKey(HardwareKey.Pound))
        assertEquals(Screen.Settings, navigator.current) // popToRoot + push
    }

    @Test
    fun `pound on settings pops back to the root - the Close hint path`() {
        navigator.push(Screen.Settings)
        assertTrue(controller.handleKey(HardwareKey.Pound))
        assertEquals(Screen.Panel, navigator.current)    // SettingsScreen's # Close
    }

    @Test
    fun `star is unassigned`() {
        assertFalse(controller.handleKey(HardwareKey.Star))
    }

    @Test
    fun `learning gate swallows every key`() {
        KeyLearningState.startLearning()
        assertFalse(controller.handleKey(HardwareKey.Call))
        assertFalse(controller.handleKey(HardwareKey.Pound))
        assertEquals(0, flips)
        assertEquals(Screen.Panel, navigator.current)
    }

    @Test
    fun `key override wins when it consumes`() {
        navigator.push(Screen.Settings)
        controller.setKeyOverride(this) { key -> key == HardwareKey.Pound }
        assertTrue(controller.handleKey(HardwareKey.Pound))   // override consumed it
        assertEquals(Screen.Settings, navigator.current)      // no toggle happened
        controller.clearKeyOverride(this)
        assertTrue(controller.handleKey(HardwareKey.Pound))
        assertEquals(Screen.Panel, navigator.current)
    }
}
