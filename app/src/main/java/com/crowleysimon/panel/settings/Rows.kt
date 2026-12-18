package com.crowleysimon.panel.settings

/**
 * Row models carry string resource *IDs* as Context-free data (family §3:
 * "prefer passing data to the UI"); only composition resolves them via
 * `stringResource`. Fields annotated `@StringRes` by documentation —
 * androidx.annotation.StringRes has no TYPE_USE target, so the annotation
 * itself cannot mark these types.
 */
sealed interface RowState {
    val id: String

    /** @StringRes */
    val label: Int
}

data class ToggleRow(
    override val id: String,
    /** @StringRes */
    override val label: Int,
    val checked: Boolean,
    val enabled: Boolean = true,
    /** @StringRes — null when the row is not restricted. */
    val disabledReason: Int? = null,
) : RowState

data class SliderRow(
    override val id: String,
    /** @StringRes */
    override val label: Int,
    val value: Int,
    val max: Int,
    val enabled: Boolean = true,
    /** @StringRes — null when the row is not restricted. */
    val disabledReason: Int? = null,
) : RowState

data class ChoiceRow(
    override val id: String,
    /** @StringRes */
    override val label: Int,
    /** Each entry is a @StringRes id. */
    val options: List<Int>,
    val selectedIndex: Int,
    /** @StringRes — optional muted note shown below the label. */
    val subtitle: Int? = null,
) : RowState

data class JumpRow(
    override val id: String,
    /** @StringRes */
    override val label: Int,
) : RowState

data class SettingsSection(
    /** @StringRes */
    val title: Int,
    val rows: List<RowState>,
)

sealed interface RowAction {
    val id: String
    data class Toggle(override val id: String) : RowAction
    data class Adjust(override val id: String, val delta: Int) : RowAction
    data class Cycle(override val id: String, val delta: Int) : RowAction
    data class Activate(override val id: String) : RowAction
}
