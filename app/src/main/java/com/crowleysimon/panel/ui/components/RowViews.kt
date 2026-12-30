package com.crowleysimon.panel.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crowleysimon.family.ui.components.HardwareSlider
import com.crowleysimon.family.ui.components.HardwareSwitch
import com.crowleysimon.family.ui.components.InlineSegmentedControl
import com.crowleysimon.family.ui.icons.FamilyIcons
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.theme.FamilyTheme

/** Presentation-only row parts: callers resolve strings; actions come in as lambdas. */

private val RowLabelAutoSize = TextAutoSize.StepBased(
    minFontSize = 9.sp,
    maxFontSize = 13.sp,
    stepSize = 0.5.sp,
)

@Composable
fun ToggleRowView(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    reason: String?,
    modifier: Modifier = Modifier,
    shortcutPosition: Int = -1,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                autoSize = RowLabelAutoSize,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                modifier = Modifier.numberedSemantics(shortcutPosition, label),
            )
            if (reason != null) {
                Text(
                    text = reason,
                    style = MaterialTheme.typography.labelSmall,
                    color = FamilyTheme.colors.danger,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        HardwareSwitch(checked = checked, onCheckedChange = null)
    }
}

@Composable
fun SliderRowView(
    label: String,
    display: String,
    value: Float,
    max: Float,
    step: Int,
    onValueStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tag: String = "",
    shortcutPosition: Int = -1,
    enabled: Boolean = true,
    reason: String? = null,
) {
    val colors = FamilyTheme.colors
    val fraction = if (max > 0f) (value / max).coerceIn(0f, 1f) else 0f
    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                autoSize = RowLabelAutoSize,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .numberedSemantics(shortcutPosition, label),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = display,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = colors.accent,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (reason != null) {
            Text(
                text = reason,
                style = MaterialTheme.typography.labelSmall,
                color = colors.danger,
            )
        }
        Spacer(Modifier.height(5.dp))
        val dragModifier = if (enabled) {
            Modifier.pointerInput(max, step) {
                var accum = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, dragAmount ->
                        val width = size.width.coerceAtLeast(1)
                        accum += (dragAmount / width) * max
                        if (accum >= step / 2f) {
                            onValueStep(1)
                            accum = 0f
                        } else if (accum <= -step / 2f) {
                            onValueStep(-1)
                            accum = 0f
                        }
                    },
                    onDragEnd = { accum = 0f },
                )
            }
        } else {
            Modifier
        }
        HardwareSlider(
            value = fraction,
            modifier = Modifier
                .fillMaxWidth()
                .then(dragModifier)
                .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier),
        )
    }
}

@Composable
fun ChoiceRowView(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    shortcutPosition: Int = -1,
    subtitle: String? = null,
    onSelect: (Int) -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            autoSize = RowLabelAutoSize,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            modifier = Modifier.numberedSemantics(shortcutPosition, label),
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = FamilyTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(5.dp))
        InlineSegmentedControl(
            options = options,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
        )
    }
}

@Composable
fun JumpRowView(
    label: String,
    modifier: Modifier = Modifier,
    shortcutPosition: Int = -1,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            autoSize = RowLabelAutoSize,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .numberedSemantics(shortcutPosition, label),
        )
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = FamilyIcons.ChevronRight,
            contentDescription = null,
            tint = FamilyTheme.colors.accent,
            modifier = Modifier.size(16.dp),
        )
    }
}
