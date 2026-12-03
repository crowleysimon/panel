package com.crowleysimon.panel.panel

import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.ChoiceRow
import com.crowleysimon.panel.settings.JumpRow
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.RowState
import com.crowleysimon.panel.settings.SliderRow
import com.crowleysimon.panel.settings.ToggleRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyHandlingTest {

    @Test
    fun `moveIndex wraps both directions and survives empty lists`() {
        assertEquals(2, moveIndex(0, -1, 3))
        assertEquals(0, moveIndex(2, 1, 3))
        assertEquals(2, moveIndex(1, 1, 3))
        assertEquals(0, moveIndex(0, -1, 0))
        assertEquals(0, moveIndex(0, 1, 0))
    }

    // --- Notifications page ---

    @Test
    fun `notification up down moves with wrap`() {
        assertEquals(
            KeyOutcome.Move(2),
            notificationsKeyHandler(index = 0, count = 3, key = PanelKey.UP),
        )
        assertEquals(
            KeyOutcome.Move(0),
            notificationsKeyHandler(index = 2, count = 3, key = PanelKey.DOWN),
        )
    }

    @Test
    fun `notification center opens selected item`() {
        assertEquals(
            KeyOutcome.Act(PageAction.OpenNotification(1)),
            notificationsKeyHandler(index = 1, count = 3, key = PanelKey.CENTER),
        )
    }

    @Test
    fun `notification left dismisses selected item`() {
        assertEquals(
            KeyOutcome.Act(PageAction.DismissNotification(1)),
            notificationsKeyHandler(index = 1, count = 3, key = PanelKey.LEFT),
        )
    }

    @Test
    fun `notification keys do nothing on empty list`() {
        assertEquals(KeyOutcome.None, notificationsKeyHandler(0, 0, PanelKey.CENTER))
        assertEquals(KeyOutcome.None, notificationsKeyHandler(0, 0, PanelKey.LEFT))
        assertEquals(KeyOutcome.Move(0), notificationsKeyHandler(0, 0, PanelKey.DOWN))
    }

    @Test
    fun `notification center and left ignore out of range index`() {
        assertEquals(KeyOutcome.None, notificationsKeyHandler(index = 5, count = 3, key = PanelKey.CENTER))
        assertEquals(KeyOutcome.None, notificationsKeyHandler(index = 5, count = 3, key = PanelKey.LEFT))
    }

    @Test
    fun `notification right and back do nothing`() {
        assertEquals(KeyOutcome.None, notificationsKeyHandler(0, 3, PanelKey.RIGHT))
        assertEquals(KeyOutcome.None, notificationsKeyHandler(0, 3, PanelKey.BACK))
    }

    @Test
    fun `center on a pending row returns undo instead of open`() {
        assertEquals(
            KeyOutcome.Act(PageAction.UndoNotification(1)),
            notificationsKeyHandler(index = 1, count = 3, key = PanelKey.CENTER, pending = true),
        )
    }

    @Test
    fun `left on a pending row does nothing - dismiss is idempotent downstream`() {
        assertEquals(
            KeyOutcome.None,
            notificationsKeyHandler(index = 1, count = 3, key = PanelKey.LEFT, pending = true),
        )
    }

    // --- Quick settings page ---

    private val rows: List<RowState> = listOf(
        ChoiceRow(
            "profile",
            R.string.row_profile,
            listOf(R.string.row_profile_ring, R.string.row_profile_vibrate, R.string.row_profile_silent),
            0,
        ),
        ToggleRow("dnd", R.string.row_dnd, checked = false),
        SliderRow("brightness", R.string.row_brightness, value = 50, max = 100),
        SliderRow("volume_media", R.string.row_volume_media, value = 5, max = 15),
        JumpRow("jump_wifi", R.string.row_jump_wifi),
    )

    @Test
    fun `settings up down moves with wrap`() {
        assertEquals(KeyOutcome.Move(4), settingsKeyHandler(rows, 0, PanelKey.UP))
        assertEquals(KeyOutcome.Move(0), settingsKeyHandler(rows, 4, PanelKey.DOWN))
    }

    @Test
    fun `left right on toggle flips`() {
        assertEquals(
            KeyOutcome.Act(PageAction.Row(RowAction.Toggle("dnd"))),
            settingsKeyHandler(rows, 1, PanelKey.LEFT),
        )
        assertEquals(
            KeyOutcome.Act(PageAction.Row(RowAction.Toggle("dnd"))),
            settingsKeyHandler(rows, 1, PanelKey.RIGHT),
        )
    }

    @Test
    fun `left right on slider steps with signed delta`() {
        assertEquals(
            KeyOutcome.Act(PageAction.Row(RowAction.Adjust("brightness", -1))),
            settingsKeyHandler(rows, 2, PanelKey.LEFT),
        )
        assertEquals(
            KeyOutcome.Act(PageAction.Row(RowAction.Adjust("brightness", 1))),
            settingsKeyHandler(rows, 2, PanelKey.RIGHT),
        )
    }

    @Test
    fun `left right on choice cycles with signed delta`() {
        assertEquals(
            KeyOutcome.Act(PageAction.Row(RowAction.Cycle("profile", -1))),
            settingsKeyHandler(rows, 0, PanelKey.LEFT),
        )
        assertEquals(
            KeyOutcome.Act(PageAction.Row(RowAction.Cycle("profile", 1))),
            settingsKeyHandler(rows, 0, PanelKey.RIGHT),
        )
    }

    @Test
    fun `center activates toggles and jumps but not sliders or choices`() {
        assertEquals(
            KeyOutcome.Act(PageAction.Row(RowAction.Toggle("dnd"))),
            settingsKeyHandler(rows, 1, PanelKey.CENTER),
        )
        assertEquals(
            KeyOutcome.Act(PageAction.Row(RowAction.Activate("jump_wifi"))),
            settingsKeyHandler(rows, 4, PanelKey.CENTER),
        )
        assertEquals(KeyOutcome.None, settingsKeyHandler(rows, 2, PanelKey.CENTER))
        assertEquals(KeyOutcome.None, settingsKeyHandler(rows, 0, PanelKey.CENTER))
    }

    @Test
    fun `left right on jump row does nothing`() {
        assertEquals(KeyOutcome.None, settingsKeyHandler(rows, 4, PanelKey.LEFT))
        assertEquals(KeyOutcome.None, settingsKeyHandler(rows, 4, PanelKey.RIGHT))
    }

    @Test
    fun `settings keys are safe on empty or out of range rows`() {
        assertEquals(KeyOutcome.None, settingsKeyHandler(emptyList(), 0, PanelKey.CENTER))
        assertEquals(KeyOutcome.Move(0), settingsKeyHandler(emptyList(), 0, PanelKey.DOWN))
        assertEquals(KeyOutcome.None, settingsKeyHandler(rows, 99, PanelKey.CENTER))
        assertEquals(KeyOutcome.None, settingsKeyHandler(rows, 99, PanelKey.LEFT))
    }

    // --- Timestamps ---

    @Test
    fun `relativeTimestamp clamps future post times to now`() {
        // The formatting itself, and its use of string resources, is covered by
        // RelativeTimestampTest under Robolectric, which can supply a Context.
        // Here we only pin the clamp, which is pure arithmetic.
        assertTrue(relativeSeconds(now = 1_000_000L, postTime = 2_000_000L) == 0L)
    }
}
