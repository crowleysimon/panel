package com.crowleysimon.panel.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crowleysimon.family.ui.components.Keycap
import com.crowleysimon.family.ui.icons.FamilyIcons
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor

/** Presentation-only row parts: callers resolve strings; actions come in as lambdas. */

/**
 * The family binds at 200 dp, where a row's content box is ~160–168 dp wide. A
 * numbered label plus the control beside it then outgrows the row at
 * titleMedium's 17 sp ("8 Notification volume" and its value, "5 Do Not
 * Disturb" and its switch), so the label steps down until it fits one line.
 *
 * `overflow = Ellipsis` is what makes the search honest: autoSize decides at
 * each candidate size by whether the single line was ellipsized. Under the
 * default Clip, its overflow test falls back to `didOverflowWidth`, which
 * reports a text *narrower* than its layout box — a clipped label reads as
 * fitting and never shrinks.
 */
private val RowLabelAutoSize = TextAutoSize.StepBased(
    minFontSize = 9.sp,
    maxFontSize = 17.sp,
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
    val badge = shortcutNumberFor(shortcutPosition)
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (badge != null) {
            Keycap(label = "$badge", modifier = Modifier.clearAndSetSemantics {})
            Spacer(Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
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
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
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
    val badge = shortcutNumberFor(shortcutPosition)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (badge != null) {
                Keycap(label = "$badge", modifier = Modifier.clearAndSetSemantics {})
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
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
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (reason != null) {
            Text(
                text = reason,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(4.dp))
        val sliderState = rememberSliderState(value = value, steps = 0, trackRange = 0f..max)
        // External changes (volume rocker, other apps) must stay authoritative,
        // so sync the thumb after each refresh.
        LaunchedEffect(value) {
            if (sliderState.value != value) sliderState.value = value
        }
        Slider(
            state = sliderState,
            onValueChange = { candidate ->
                val diff = candidate - value
                when {
                    diff >= step / 2f -> onValueStep(1)
                    diff <= -step / 2f -> onValueStep(-1)
                }
            },
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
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
) {
    val motion = MaterialTheme.motionScheme
    val badge = shortcutNumberFor(shortcutPosition)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (badge != null) {
                Keycap(label = "$badge", modifier = Modifier.clearAndSetSemantics {})
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                autoSize = RowLabelAutoSize,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                modifier = Modifier.numberedSemantics(shortcutPosition, label),
            )
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // Three option pills need ~181 dp at the designed 12 dp padding;
            // the 200 dp binding leaves ~160-168 dp of row content, so only
            // there do the pills tighten to seat every option on one line.
            // Wider widths keep the designed 12 dp padding.
            val pillPadding = if (maxWidth < 184.dp) 8.dp else 12.dp
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { index, option ->
                    val active = index == selectedIndex
                    val pillBg by animateColorAsState(
                        targetValue = if (active) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        animationSpec = motion.fastEffectsSpec(),
                        label = "choicePillBg",
                    )
                    val pillFg by animateColorAsState(
                        targetValue = if (active) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = motion.fastEffectsSpec(),
                        label = "choicePillFg",
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .padding(horizontal = pillPadding, vertical = 6.dp),
                    ) {
                        Text(
                            text = option,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = pillFg,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun JumpRowView(
    label: String,
    modifier: Modifier = Modifier,
    shortcutPosition: Int = -1,
) {
    val badge = shortcutNumberFor(shortcutPosition)
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (badge != null) {
            Keycap(label = "$badge", modifier = Modifier.clearAndSetSemantics {})
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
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
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
    }
}
