package com.crowleysimon.panel.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.crowleysimon.panel.R
import com.crowleysimon.panel.panel.KeyOutcome
import com.crowleysimon.panel.panel.PageAction
import com.crowleysimon.panel.panel.PanelKey
import com.crowleysimon.panel.panel.settingsKeyHandler
import com.crowleysimon.panel.settings.ChoiceRow
import com.crowleysimon.panel.settings.JumpRow
import com.crowleysimon.panel.settings.JumpTarget
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.RowState
import com.crowleysimon.panel.settings.SettingsController
import com.crowleysimon.panel.settings.SliderRow
import com.crowleysimon.panel.settings.ToggleRow
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.components.Softkey
import com.crowleysimon.family.ui.components.SoftkeyBar
import com.crowleysimon.family.ui.input.shortcutNumberFor
import com.crowleysimon.panel.ui.collectAsCompatState
import com.crowleysimon.panel.ui.components.ChoiceRowView
import com.crowleysimon.panel.ui.components.JumpRowView
import com.crowleysimon.panel.ui.components.ListOverflowMarker
import com.crowleysimon.panel.ui.components.SliderRowView
import com.crowleysimon.panel.ui.components.ToggleRowView
import com.crowleysimon.panel.ui.nav.AppController
import com.crowleysimon.panel.ui.nav.HardwareKey
import com.crowleysimon.panel.ui.nav.Navigator
import com.crowleysimon.panel.ui.nav.Screen

/** Order must match ThemeMode.entries / HintBarStyle.entries (labels come from resources). */
private val themeEntries = listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark)
private val hintEntries = listOf(R.string.hint_style_default, R.string.hint_style_compact, R.string.hint_style_off)

sealed interface SettingsRoute {
    data class CycleTheme(val direction: Int) : SettingsRoute
    data class CycleHintBar(val direction: Int) : SettingsRoute
    data class Jump(val target: JumpTarget) : SettingsRoute
    data object OpenSetup : SettingsRoute
    data object None : SettingsRoute
}

fun routeSettingsRow(action: RowAction): SettingsRoute = when (action) {
    is RowAction.Cycle -> when (action.id) {
        RowIds.THEME -> SettingsRoute.CycleTheme(action.delta)
        RowIds.HINT_STYLE -> SettingsRoute.CycleHintBar(action.delta)
        else -> SettingsRoute.None
    }

    is RowAction.Activate -> when (action.id) {
        RowIds.JUMP_WIFI -> SettingsRoute.Jump(JumpTarget.WIFI)
        RowIds.JUMP_BLUETOOTH -> SettingsRoute.Jump(JumpTarget.BLUETOOTH)
        RowIds.JUMP_AIRPLANE -> SettingsRoute.Jump(JumpTarget.AIRPLANE)
        RowIds.JUMP_BATTERY -> SettingsRoute.Jump(JumpTarget.BATTERY_SAVER)
        RowIds.PANEL_SETUP -> SettingsRoute.OpenSetup
        else -> SettingsRoute.None
    }

    else -> SettingsRoute.None
}

@Composable
fun SettingsScreen(
    navigator: Navigator,
    controller: AppController,
    onJump: (JumpTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: SettingsViewModel = hiltViewModel()
    val themeMode by viewModel.themeMode.collectAsCompatState()
    val hintBarStyle by viewModel.hintBarStyle.collectAsCompatState()
    val saveError by viewModel.saveError.collectAsCompatState()
    val snackbar = remember { SnackbarHostState() }
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }

    val rows = remember(themeMode, hintBarStyle) {
        listOf<RowState>(
            ChoiceRow(
                id = RowIds.THEME,
                label = R.string.row_theme,
                options = themeEntries,
                selectedIndex = themeMode.ordinal,
                subtitle = R.string.row_family_default_subtitle,
            ),
            ChoiceRow(
                id = RowIds.HINT_STYLE,
                label = R.string.row_hint_bar_style,
                options = hintEntries,
                selectedIndex = hintBarStyle.ordinal,
                subtitle = R.string.row_family_default_subtitle,
            ),
            JumpRow(RowIds.JUMP_WIFI, R.string.row_jump_wifi),
            JumpRow(RowIds.JUMP_BLUETOOTH, R.string.row_jump_bluetooth),
            JumpRow(RowIds.JUMP_AIRPLANE, R.string.row_jump_airplane),
            JumpRow(RowIds.JUMP_BATTERY, R.string.row_jump_battery),
            JumpRow(RowIds.PANEL_SETUP, R.string.row_open_panel_setup),
        )
    }

    val saveErrorMessage = saveError?.let { stringResource(it) }
    LaunchedEffect(saveError) {
        val message = saveErrorMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        viewModel.dismissSaveError()
    }

    fun apply(action: RowAction) {
        when (val route = routeSettingsRow(action)) {
            is SettingsRoute.CycleTheme -> viewModel.cycleTheme(route.direction)
            is SettingsRoute.CycleHintBar -> viewModel.cycleHintBarStyle(route.direction)
            is SettingsRoute.Jump -> onJump(route.target)
            SettingsRoute.OpenSetup -> navigator.push(Screen.Setup)
            SettingsRoute.None -> Unit
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.title_settings))
        SettingsContent(
            rows = rows,
            selectedIndex = selectedIndex,
            onSelectedIndexChange = { selectedIndex = it },
            onRowAction = ::apply,
            modifier = Modifier.weight(1f),
        )
        SnackbarHost(snackbar)
        val centerSoftkey = rows.getOrNull(selectedIndex)
            ?.takeIf { row -> row is ChoiceRow }
            ?.let {
                Softkey("←→", stringResource(R.string.hint_change)) {
                    val outcome = settingsKeyHandler(rows, selectedIndex, PanelKey.RIGHT)
                    if (outcome is KeyOutcome.Act && outcome.action is PageAction.Row) {
                        apply(outcome.action.action)
                    }
                }
            }
        SoftkeyBar(
            left = Softkey(
                stringResource(R.string.key_call),
                stringResource(R.string.common_other_page),
            ) { controller.handleKey(HardwareKey.Call) },
            center = centerSoftkey,
            right = Softkey("#", stringResource(R.string.common_close)) {
                controller.handleKey(HardwareKey.Pound)
            },
        )
    }
}

/** Internal (not private) so the JVM gate's SettingsContentTest can drive it directly. */
@Composable
internal fun SettingsContent(
    rows: List<RowState>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    onRowAction: (RowAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    fun emitKey(key: PanelKey) {
        val outcome = settingsKeyHandler(rows, selectedIndex, key)
        if (outcome is KeyOutcome.Act && outcome.action is PageAction.Row) {
            onRowAction(outcome.action.action)
        }
    }

    /**
     * Act on the CONFIRMED item's own index. A number-key press updates the
     * selection and confirms in one dispatch, before any recomposition could
     * move the `selectedIndex` parameter, so routing through [emitKey] here
     * would act on whichever row was selected *before* the digit was pressed.
     */
    fun confirmItem(item: RowState) {
        val outcome = settingsKeyHandler(rows, rows.indexOf(item), PanelKey.CENTER)
        if (outcome is KeyOutcome.Act && outcome.action is PageAction.Row) {
            onRowAction(outcome.action.action)
        }
    }

    fun tapAction(row: RowState): RowAction? = when (row) {
        is ChoiceRow -> RowAction.Cycle(row.id, 1)
        is JumpRow -> RowAction.Activate(row.id)
        is ToggleRow -> RowAction.Toggle(row.id)
        is SliderRow -> null
    }

    val listState = rememberLazyListState()
    Column(modifier = modifier) {
        DpadList(
            items = rows,
            keyOf = { it.id },
            selectedIndex = selectedIndex,
            onSelectedIndexChange = onSelectedIndexChange,
            onConfirm = { item -> confirmItem(item) },
            modifier = Modifier.weight(1f),
            listState = listState,
            numberedItems = rows.size.coerceAtMost(9),
            onHorizontal = { direction ->
                emitKey(if (direction < 0) PanelKey.LEFT else PanelKey.RIGHT)
                true
            },
            row = { row, focused ->
                val index = rows.indexOf(row)
                FocusableRow(
                    focused = focused,
                    shortcutNumber = shortcutNumberFor(index),
                    hideShortcutSemantics = true,
                    modifier = Modifier.testTag("row_${row.id}"),
                    onClick = tapAction(row)?.let { action -> { onRowAction(action) } },
                ) {
                    val label = stringResource(row.label)
                    when (row) {
                        is ChoiceRow -> ChoiceRowView(
                            label = label,
                            options = row.options.map { stringResource(it) },
                            selectedIndex = row.selectedIndex,
                            shortcutPosition = index,
                            subtitle = row.subtitle?.let { stringResource(it) },
                            onSelect = { target ->
                                val delta = target - row.selectedIndex
                                if (delta != 0) onRowAction(RowAction.Cycle(row.id, delta))
                            },
                        )

                        is JumpRow -> JumpRowView(label = label, shortcutPosition = index)

                        is ToggleRow -> ToggleRowView(
                            label = label,
                            checked = row.checked,
                            enabled = row.enabled,
                            reason = row.disabledReason?.let { stringResource(it) },
                            shortcutPosition = index,
                        )

                        is SliderRow -> SliderRowView(
                            label = label,
                            display = if (row.id == RowIds.BRIGHTNESS) "${row.value}%" else "${row.value}",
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
                        )
                    }
                }
            },
        )
        ListOverflowMarker(listState = listState, itemCount = rows.size)
    }
}
