package com.crowleysimon.panel.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PanelStateMachineTest {

    private fun fresh(): PanelStateMachine =
        PanelStateMachine().apply {
            onCreate()
            onResume()          // the real activity resumes right after creation
        }

    @Test
    fun `fresh create opens notifications page`() {
        assertEquals(PanelPage.NOTIFICATIONS, fresh().state.page)
    }

    @Test
    fun `first press flips to quick settings`() {
        val m = fresh()
        m.onNewIntent(1_000_000L)
        assertEquals(PanelPage.QUICK_SETTINGS, m.state.page)
    }

    @Test
    fun `second press flips back to notifications`() {
        val m = fresh()
        m.onNewIntent(1_000_000L)
        m.onNewIntent(1_001_000L)
        assertEquals(PanelPage.NOTIFICATIONS, m.state.page)
    }

    @Test
    fun `press within 300ms of previous flip is ignored`() {
        val m = fresh()
        m.onNewIntent(1_000_000L)          // -> QUICK_SETTINGS
        m.onNewIntent(1_000_200L)          // bounce: ignored
        assertEquals(PanelPage.QUICK_SETTINGS, m.state.page)
        m.onNewIntent(1_000_400L)          // 400ms after the real flip -> flips
        assertEquals(PanelPage.NOTIFICATIONS, m.state.page)
    }

    @Test
    fun `pause without own jump resets to notifications`() {
        val m = fresh()
        m.onNewIntent(1_000_000L)          // QUICK_SETTINGS
        m.onPause()
        assertEquals(PanelPage.NOTIFICATIONS, m.state.page)
    }

    @Test
    fun `own jump preserves page across pause and is consumed on resume`() {
        val m = fresh()
        m.onNewIntent(1_000_000L)          // QUICK_SETTINGS
        m.markOwnJump()
        m.onPause()
        assertEquals(PanelPage.QUICK_SETTINGS, m.state.page)
        m.onResume()                       // consumes the flag
        assertFalse(m.state.ownJumpPending)
        m.onPause()                        // next unrelated pause resets normally
        assertEquals(PanelPage.NOTIFICATIONS, m.state.page)
    }

    @Test
    fun `clearing own jump after failed jump makes pause reset`() {
        val m = fresh()
        m.onNewIntent(1_000_000L)          // QUICK_SETTINGS
        m.markOwnJump()
        m.clearOwnJump()                   // e.g. ActivityNotFoundException
        m.onPause()
        assertEquals(PanelPage.NOTIFICATIONS, m.state.page)
    }

    @Test
    fun `press while stopped after an interruption is a fresh open, not a flip`() {
        val m = fresh()
        m.onNewIntent(1_000_000L)          // visible: QUICK_SETTINGS
        m.onPause()                        // stopped: page reset to NOTIFICATIONS
        m.onNewIntent(1_005_000L)          // button press from launcher/other app
        assertEquals(PanelPage.NOTIFICATIONS, m.state.page)
        m.onResume()
        m.onNewIntent(1_006_000L)          // now visible: flips normally
        assertEquals(PanelPage.QUICK_SETTINGS, m.state.page)
    }

    @Test
    fun `press while stopped during a settings jump keeps the jumped page`() {
        val m = fresh()
        m.onNewIntent(1_000_000L)          // visible: QUICK_SETTINGS
        m.markOwnJump()                    // jumped to e.g. Wi-Fi settings
        m.onPause()                        // stopped, own jump: page preserved
        m.onNewIntent(1_005_000L)          // button pressed while Settings is on top
        assertEquals(PanelPage.QUICK_SETTINGS, m.state.page)
        m.onResume()                       // consumes the flag, still no flip
        assertEquals(PanelPage.QUICK_SETTINGS, m.state.page)
        assertFalse(m.state.ownJumpPending)
    }
}
