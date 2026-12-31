package com.crowleysimon.panel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.icons.FamilyIcons
import com.crowleysimon.family.ui.theme.FamilyTheme
import com.crowleysimon.panel.R

/**
 * Passive short-screen scroll indicator placed beneath a [LazyListState]-backed
 * `DpadList`: advertises how many rows continue below the fold and vanishes as
 * soon as the last row is visible.
 */
@Composable
fun ListOverflowMarker(
    listState: LazyListState,
    itemCount: Int,
    modifier: Modifier = Modifier,
) {
    if (!listState.canScrollForward) return
    val remaining by remember(listState, itemCount) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
            when {
                itemCount == 0 -> 0
                lastVisible == null -> itemCount
                // A partly clipped final row still counts as one more below.
                else -> (itemCount - 1 - lastVisible).coerceAtLeast(1)
            }
        }
    }
    val colors = FamilyTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background),
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .semantics(mergeDescendants = true) {}
                .testTag("list_overflow"),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = FamilyIcons.ChevronDown,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = stringResource(R.string.list_more, remaining),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = colors.accent,
                maxLines = 1,
            )
        }
    }
}
