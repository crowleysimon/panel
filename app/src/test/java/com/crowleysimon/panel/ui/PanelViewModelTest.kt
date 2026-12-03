package com.crowleysimon.panel.ui

import com.crowleysimon.panel.state.PanelPage
import com.crowleysimon.panel.testing.MutableClock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class PanelViewModelTest {

    private fun vmAt(millis: Long = 1_000_000L): Pair<PanelViewModel, MutableClock> {
        val clock = MutableClock(Instant.ofEpochMilli(millis), ZoneOffset.UTC)
        return PanelViewModel(clock) to clock
    }

    @Test
    fun `fresh create lands on notifications`() {
        val (vm, _) = vmAt()
        vm.onCreate()
        vm.onResume()          // production always resumes right after create
        assertEquals(PanelPage.NOTIFICATIONS, vm.state.value.page)
        assertEquals(1_000_000L, vm.now.value)
    }

    @Test
    fun `press flips and the injected clock debounces`() {
        val (vm, clock) = vmAt()
        vm.onCreate()
        vm.onResume()          // production always resumes right after create
        vm.onNewIntent()                       // clock at t0 -> QUICK_SETTINGS
        assertEquals(PanelPage.QUICK_SETTINGS, vm.state.value.page)
        vm.onNewIntent()                      // same instant: debounced
        assertEquals(PanelPage.QUICK_SETTINGS, vm.state.value.page)
        clock.advanceByMillis(400)
        vm.onNewIntent()
        assertEquals(PanelPage.NOTIFICATIONS, vm.state.value.page)
    }

    @Test
    fun `stopped panel does not flip on press`() {
        val (vm, _) = vmAt()
        vm.onCreate()
        vm.onResume()          // production always resumes right after create
        vm.onNewIntent()                      // QUICK_SETTINGS while visible
        vm.onPause()
        vm.onNewIntent()                      // stopped: fresh-open semantics
        assertEquals(PanelPage.NOTIFICATIONS, vm.state.value.page)
    }

    @Test
    fun `own jump survives pause and clears on resume`() {
        val (vm, _) = vmAt()
        vm.onCreate()
        vm.onResume()          // production always resumes right after create
        vm.onNewIntent()
        vm.markOwnJump()
        vm.onPause()
        assertEquals(PanelPage.QUICK_SETTINGS, vm.state.value.page)
        vm.onResume()
        assertEquals(false, vm.state.value.ownJumpPending)
    }

    @Test
    fun `flip shares the debounce path`() {
        val (vm, clock) = vmAt()
        vm.onCreate()
        vm.onResume()          // production always resumes right after create
        vm.onNewIntent()                      // QUICK_SETTINGS
        clock.advanceByMillis(400)
        vm.flip()                             // Call key -> back to notifications
        assertEquals(PanelPage.NOTIFICATIONS, vm.state.value.page)
    }
}
