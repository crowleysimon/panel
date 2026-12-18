package com.crowleysimon.panel.ui.screens.quicksettings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.ListPosition
import com.crowleysimon.family.ui.components.SectionHeader
import com.crowleysimon.panel.panel.KeyOutcome
import com.crowleysimon.panel.panel.PageAction
import com.crowleysimon.panel.panel.PanelKey
import com.crowleysimon.panel.panel.settingsKeyHandler
import com.crowleysimon.panel.settings.ChoiceRow
import com.crowleysimon.panel.settings.JumpRow
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.RowState
import com.crowleysimon.panel.settings.SettingsController
import com.crowleysimon.panel.settings.SettingsSection
import com.crowleysimon.panel.settings.SliderRow
import com.crowleysimon.panel.settings.ToggleRow
import com.crowleysimon.panel.ui.components.ChoiceRowView
import com.crowleysimon.panel.ui.components.JumpRowView
import com.crowleysimon.panel.ui.components.ListOverflowMarker
import com.crowleysimon.panel.ui.components.SliderRowView
import com.crowleysimon.panel.ui.components.ToggleRowView

/** A row plus its section header (if first in section) and segmented card position. */
private data class SectionedRow(
    val row: RowState,
    @param:StringRes val sectionTitle: Int?,
    val position: ListPosition,
)

@Composable
fun QuickSettingsBody(
    sections: List<SettingsSection>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    onRowAction: (RowAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(sections) { sections.flatMap { it.rows } }
    val sectioned = remember(sections) {
        sections.flatMap { section ->
            val last = section.rows.lastIndex
            section.rows.mapIndexed { rowIndex, row ->
                val position = when {
                    last == 0 -> ListPosition.Single
                    rowIndex == 0 -> ListPosition.First
                    rowIndex == last -> ListPosition.Last
                    else -> ListPosition.Middle
                }
                SectionedRow(row, if (rowIndex == 0) section.title else null, position)
            }
        }
    }

    fun routeRowAction(outcome: KeyOutcome) {
        if (outcome is KeyOutcome.Act && outcome.action is PageAction.Row) {
            onRowAction(outcome.action.action)
        }
    }

    fun tapAction(row: RowState): RowAction? = when (row) {
        is ToggleRow -> RowAction.Toggle(row.id)
        is JumpRow -> RowAction.Activate(row.id)
        is ChoiceRow -> RowAction.Cycle(row.id, 1)
        is SliderRow -> null                       // sliders react to drag, not tap
    }

    val listState = rememberLazyListState()
    Column(modifier = modifier.fillMaxSize()) {
        DpadList(
            items = sectioned,
            keyOf = { it.row.id },
            selectedIndex = selectedIndex,
            onSelectedIndexChange = onSelectedIndexChange,
            // Act on the CONFIRMED item's own index: a number-key press updates the
            // selection and confirms in one dispatch, before any recomposition could
            // move the `selectedIndex` parameter (numberKeySelectsAndActivatesThatRow).
            onConfirm = { item ->
                routeRowAction(settingsKeyHandler(rows, sectioned.indexOf(item), PanelKey.CENTER))
            },
            modifier = Modifier.weight(1f),
            listState = listState,
            numberedItems = sectioned.size.coerceAtMost(9),
            onHorizontal = { direction ->
                val key = if (direction < 0) PanelKey.LEFT else PanelKey.RIGHT
                routeRowAction(settingsKeyHandler(rows, selectedIndex, key))
                true
            },
            row = { item, focused ->
                val index = sectioned.indexOf(item)
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (item.sectionTitle != null) {
                        SectionHeader(stringResource(item.sectionTitle))
                    }
                    FocusableRow(
                        focused = focused,
                        position = item.position,
                        modifier = Modifier.testTag("row_${item.row.id}"),
                        onClick = tapAction(item.row)?.let { action -> { onRowAction(action) } },
                    ) {
                        when (val row = item.row) {
                            is SliderRow -> SliderRowView(
                                label = stringResource(row.label),
                                display = if (row.id == RowIds.BRIGHTNESS) {
                                    "${row.value}%"
                                } else {
                                    "${row.value}/${row.max}"
                                },
                                value = row.value.toFloat(),
                                max = row.max.toFloat(),
                                step = if (row.id == RowIds.BRIGHTNESS) {
                                    SettingsController.BRIGHTNESS_STEP_PERCENT
                                } else {
                                    1
                                },
                                onValueStep = { delta -> onRowAction(RowAction.Adjust(row.id, delta)) },
                                tag = "slider_${row.id}",
                                shortcutPosition = index,
                                enabled = row.enabled,
                                reason = row.disabledReason?.let { stringResource(it) },
                            )

                            is ToggleRow -> ToggleRowView(
                                label = stringResource(row.label),
                                checked = row.checked,
                                enabled = row.enabled,
                                reason = row.disabledReason?.let { stringResource(it) },
                                shortcutPosition = index,
                            )

                            is ChoiceRow -> ChoiceRowView(
                                label = stringResource(row.label),
                                options = row.options.map { stringResource(it) },
                                selectedIndex = row.selectedIndex,
                                shortcutPosition = index,
                            )

                            is JumpRow -> JumpRowView(
                                label = stringResource(row.label),
                                shortcutPosition = index,
                            )
                        }
                    }
                }
            },
        )
        ListOverflowMarker(listState = listState, itemCount = sectioned.size)
    }
}
