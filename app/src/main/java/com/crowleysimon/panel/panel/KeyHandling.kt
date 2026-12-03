package com.crowleysimon.panel.panel

import android.content.Context
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.ChoiceRow
import com.crowleysimon.panel.settings.JumpRow
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.RowState
import com.crowleysimon.panel.settings.SliderRow
import com.crowleysimon.panel.settings.ToggleRow

enum class PanelKey { UP, DOWN, LEFT, RIGHT, CENTER, BACK }

sealed interface KeyOutcome {
    data object None : KeyOutcome
    data class Move(val index: Int) : KeyOutcome
    data class Act(val action: PageAction) : KeyOutcome
}

sealed interface PageAction {
    data class OpenNotification(val index: Int) : PageAction
    data class DismissNotification(val index: Int) : PageAction
    data class UndoNotification(val index: Int) : PageAction
    data class Row(val action: RowAction) : PageAction
}

fun moveIndex(index: Int, delta: Int, count: Int): Int {
    if (count <= 0) return 0
    return (index + delta).mod(count)
}

/**
 * [pending] describes the focused row: a pending row cannot be opened (CENTER
 * undoes instead) and cannot be dismissed again (LEFT is a no-op; spec §5.2).
 */
fun notificationsKeyHandler(
    index: Int,
    count: Int,
    key: PanelKey,
    pending: Boolean = false,
): KeyOutcome {
    val inRange = index in 0 until count
    return when (key) {
        PanelKey.UP -> KeyOutcome.Move(moveIndex(index, -1, count))
        PanelKey.DOWN -> KeyOutcome.Move(moveIndex(index, 1, count))
        PanelKey.CENTER -> if (!inRange) {
            KeyOutcome.None
        } else if (pending) {
            KeyOutcome.Act(PageAction.UndoNotification(index))
        } else {
            KeyOutcome.Act(PageAction.OpenNotification(index))
        }

        PanelKey.LEFT -> if (inRange && !pending) {
            KeyOutcome.Act(PageAction.DismissNotification(index))
        } else {
            KeyOutcome.None
        }

        PanelKey.RIGHT, PanelKey.BACK -> KeyOutcome.None
    }
}

fun settingsKeyHandler(rows: List<RowState>, index: Int, key: PanelKey): KeyOutcome {
    val row = rows.getOrNull(index)
    return when (key) {
        PanelKey.UP -> KeyOutcome.Move(moveIndex(index, -1, rows.size))
        PanelKey.DOWN -> KeyOutcome.Move(moveIndex(index, 1, rows.size))
        PanelKey.LEFT -> act(row) {
            when (it) {
                is ToggleRow -> RowAction.Toggle(it.id)
                is SliderRow -> RowAction.Adjust(it.id, -1)
                is ChoiceRow -> RowAction.Cycle(it.id, -1)
                is JumpRow -> null
            }
        }
        PanelKey.RIGHT -> act(row) {
            when (it) {
                is ToggleRow -> RowAction.Toggle(it.id)
                is SliderRow -> RowAction.Adjust(it.id, 1)
                is ChoiceRow -> RowAction.Cycle(it.id, 1)
                is JumpRow -> null
            }
        }
        PanelKey.CENTER -> act(row) {
            when (it) {
                is ToggleRow -> RowAction.Toggle(it.id)
                is JumpRow -> RowAction.Activate(it.id)
                is SliderRow, is ChoiceRow -> null
            }
        }
        PanelKey.BACK -> KeyOutcome.None
    }
}

private fun act(row: RowState?, make: (RowState) -> RowAction?): KeyOutcome {
    if (row == null) return KeyOutcome.None
    val action = make(row) ?: return KeyOutcome.None
    return KeyOutcome.Act(PageAction.Row(action))
}

/**
 * Compact relative time for a dense notification list. The strings are resources
 * so they can be translated, but the format stays short: "5m" rather than
 * "5 min ago", because the row has little width to spend.
 */
fun relativeTimestamp(context: Context, now: Long, postTime: Long): String {
    val seconds = relativeSeconds(now = now, postTime = postTime)
    return when {
        seconds < 60 -> context.getString(R.string.time_now)
        seconds < 3600 -> context.getString(R.string.time_minutes_short, seconds / 60)
        seconds < 86_400 -> context.getString(R.string.time_hours_short, seconds / 3600)
        else -> context.getString(R.string.time_days_short, seconds / 86_400)
    }
}

/** Whole seconds elapsed, clamped at zero so a future post time reads "now". */
fun relativeSeconds(now: Long, postTime: Long): Long =
    ((now - postTime).coerceAtLeast(0)) / 1000
