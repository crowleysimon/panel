package com.crowleysimon.panel.ui.screens.settings

import com.crowleysimon.panel.settings.JumpTarget
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.RowIds
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRoutingTest {

    @Test
    fun `cycle actions route to theme and hint bar`() {
        assertEquals(SettingsRoute.CycleTheme(1), routeSettingsRow(RowAction.Cycle(RowIds.THEME, 1)))
        assertEquals(SettingsRoute.CycleHintBar(-1), routeSettingsRow(RowAction.Cycle(RowIds.HINT_STYLE, -1)))
    }

    @Test
    fun `activate routes jumps and the setup entry`() {
        assertEquals(SettingsRoute.Jump(JumpTarget.WIFI), routeSettingsRow(RowAction.Activate(RowIds.JUMP_WIFI)))
        assertEquals(SettingsRoute.Jump(JumpTarget.BATTERY_SAVER), routeSettingsRow(RowAction.Activate(RowIds.JUMP_BATTERY)))
        assertEquals(SettingsRoute.OpenSetup, routeSettingsRow(RowAction.Activate(RowIds.PANEL_SETUP)))
    }

    @Test
    fun `unexpected actions route to none`() {
        assertEquals(SettingsRoute.None, routeSettingsRow(RowAction.Toggle(RowIds.THEME)))
        assertEquals(SettingsRoute.None, routeSettingsRow(RowAction.Adjust(RowIds.JUMP_WIFI, 1)))
        assertEquals(SettingsRoute.None, routeSettingsRow(RowAction.Cycle(RowIds.JUMP_WIFI, 1)))
    }
}
