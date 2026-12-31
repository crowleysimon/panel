package com.crowleysimon.panel.ui.screens.notifications

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.icons.FamilyIcons
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor
import com.crowleysimon.panel.R
import com.crowleysimon.panel.media.NowPlayingState
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.panel.KeyOutcome
import com.crowleysimon.panel.panel.PageAction
import com.crowleysimon.panel.panel.PanelKey
import com.crowleysimon.panel.panel.notificationsKeyHandler
import com.crowleysimon.panel.panel.relativeTimestamp
import com.crowleysimon.panel.ui.components.ListOverflowMarker
import kotlin.math.abs

internal const val NOW_PLAYING_ROW_KEY = "now_playing"

private sealed interface NotificationListEntry {
    val key: String

    data class NowPlaying(val state: NowPlayingState) : NotificationListEntry {
        override val key: String = NOW_PLAYING_ROW_KEY
    }

    data class Notification(val item: NotificationItem) : NotificationListEntry {
        override val key: String = item.key
    }
}

@Composable
fun NotificationsBody(
    items: List<NotificationItem>,
    selectedIndex: Int,
    pendingKeys: Set<String>,
    now: Long,
    accessGranted: Boolean,
    onSelectedIndexChange: (Int) -> Unit,
    onOpen: (NotificationItem) -> Unit,
    onDismiss: (NotificationItem) -> Unit,
    onUndo: (NotificationItem) -> Unit,
    onRequestAccess: () -> Unit,
    modifier: Modifier = Modifier,
    nowPlaying: NowPlayingState? = null,
    onTogglePlayPause: () -> Unit = {},
    onSkipBack: () -> Unit = {},
    onSkipForward: () -> Unit = {},
    onOpenPlayer: () -> Unit = {},
    snapshotAvailable: Boolean = true,
) {
    if (!accessGranted) {
        NotificationAccessRow(onRequestAccess = onRequestAccess, modifier = modifier)
        return
    }

    if (!snapshotAvailable) {
        EmptyState(
            title = stringResource(R.string.notifications_unavailable),
            subtitle = stringResource(R.string.notifications_empty_hint),
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    val entries = buildList {
        if (nowPlaying != null) add(NotificationListEntry.NowPlaying(nowPlaying))
        items.forEach { add(NotificationListEntry.Notification(it)) }
    }

    // Re-homes the machine's clamp (deleted in Task 9): a shrinking list must
    // never leave the selection out of range.
    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty() && selectedIndex > entries.lastIndex) {
            onSelectedIndexChange(entries.lastIndex)
        }
    }

    if (entries.isEmpty()) {
        EmptyState(
            title = stringResource(R.string.notifications_empty),
            subtitle = stringResource(R.string.notifications_empty_hint),
            icon = FamilyIcons.Bell,
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    fun routeConfirm(item: NotificationItem) {
        val index = items.indexOfFirst { it.key == item.key }
        val current = items.getOrNull(index) ?: return
        val outcome = notificationsKeyHandler(
            index = index,
            count = items.size,
            key = PanelKey.CENTER,
            pending = current.key in pendingKeys,
        )
        when ((outcome as? KeyOutcome.Act)?.action) {
            is PageAction.OpenNotification -> onOpen(current)
            is PageAction.UndoNotification -> onUndo(current)
            else -> Unit
        }
    }

    val listState = rememberLazyListState()
    Column(modifier = modifier.fillMaxSize()) {
        DpadList(
            items = entries,
            keyOf = { it.key },
            selectedIndex = selectedIndex,
            onSelectedIndexChange = onSelectedIndexChange,
            onConfirm = { entry ->
                when (entry) {
                    is NotificationListEntry.NowPlaying -> onTogglePlayPause()
                    is NotificationListEntry.Notification -> routeConfirm(entry.item)
                }
            },
            modifier = Modifier.weight(1f),
            listState = listState,
            numberedItems = entries.size.coerceAtMost(9),
            onHorizontal = { direction ->
                when (val entry = entries.getOrNull(selectedIndex)) {
                    null -> true
                    is NotificationListEntry.NowPlaying -> {
                        if (direction < 0) onSkipBack() else onSkipForward()
                        true
                    }
                    is NotificationListEntry.Notification -> {
                        val index = items.indexOfFirst { it.key == entry.item.key }
                        val item = items.getOrNull(index) ?: return@DpadList true
                        if (direction < 0) {
                            val outcome = notificationsKeyHandler(
                                index = index,
                                count = items.size,
                                key = PanelKey.LEFT,
                                pending = item.key in pendingKeys,
                            )
                            if ((outcome as? KeyOutcome.Act)?.action is PageAction.DismissNotification) {
                                onDismiss(item)
                            }
                            true                                  // pending row: None, consumed (spec §5.2)
                        } else if (item.key in pendingKeys) {
                            onUndo(item)
                            true
                        } else {
                            true                                  // right with nothing pending: consume
                        }
                    }
                }
            },
            row = { entry, focused ->
                val index = entries.indexOf(entry)
                when (entry) {
                    is NotificationListEntry.NowPlaying -> NowPlayingRow(
                        state = entry.state,
                        index = index,
                        focused = focused,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipBack = onSkipBack,
                        onSkipForward = onSkipForward,
                        onOpenPlayer = onOpenPlayer,
                    )
                    is NotificationListEntry.Notification -> NotificationRow(
                        item = entry.item,
                        index = index,
                        focused = focused,
                        pending = entry.item.key in pendingKeys,
                        now = now,
                        onConfirm = { routeConfirm(entry.item) },
                        onDismissGesture = { onDismiss(entry.item) },
                    )
                }
            },
        )
        ListOverflowMarker(listState = listState, itemCount = entries.size)
    }
}

@Composable
private fun NowPlayingRow(
    state: NowPlayingState,
    index: Int,
    focused: Boolean,
    onTogglePlayPause: () -> Unit,
    onSkipBack: () -> Unit,
    onSkipForward: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    FocusableRow(
        focused = focused,
        shortcutNumber = shortcutNumberFor(index),
        hideShortcutSemantics = true,
        modifier = Modifier.testTag("now_playing_row"),
        onClick = null,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("now_playing_open")
                .clickable(role = Role.Button, onClick = onOpenPlayer),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(
                        if (state.isPlaying) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (state.isPlaying) FamilyIcons.Pause else FamilyIcons.Play,
                    contentDescription = null,
                    tint = if (state.isPlaying) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.now_playing_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.numberedSemantics(index, state.title),
                )
                if (state.subtitle != null) {
                    Text(
                        text = state.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NowPlayingControlButton(
                icon = FamilyIcons.ChevronLeft,
                contentDescription = stringResource(R.string.now_playing_skip_back),
                emphasized = false,
                onClick = onSkipBack,
                modifier = Modifier
                    .weight(1f)
                    .testTag("now_playing_back"),
            )
            NowPlayingControlButton(
                icon = if (state.isPlaying) FamilyIcons.Pause else FamilyIcons.Play,
                contentDescription = stringResource(
                    if (state.isPlaying) R.string.now_playing_pause else R.string.now_playing_play,
                ),
                emphasized = true,
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .weight(1f)
                    .testTag("now_playing_play_pause"),
            )
            NowPlayingControlButton(
                icon = FamilyIcons.ChevronRight,
                contentDescription = stringResource(R.string.now_playing_skip_forward),
                emphasized = false,
                onClick = onSkipForward,
                modifier = Modifier
                    .weight(1f)
                    .testTag("now_playing_forward"),
            )
        }
    }
}

@Composable
private fun NowPlayingControlButton(
    icon: ImageVector,
    contentDescription: String,
    emphasized: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (emphasized) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val fg = if (emphasized) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun NotificationRow(
    item: NotificationItem,
    index: Int,
    focused: Boolean,
    pending: Boolean,
    now: Long,
    onConfirm: () -> Unit,
    onDismissGesture: () -> Unit,
) {
    val detectors = Modifier
        .testTag("notif_${item.key}")
        .pointerInput(item.key) {
            var total = 0f
            detectHorizontalDragGestures(
                onHorizontalDrag = { _, delta -> total += delta },
                onDragEnd = {
                    if (abs(total) >= 96.dp.toPx()) onDismissGesture()
                    total = 0f
                },
            )
        }
        .pointerInput(item.key) {
            detectTapGestures(
                onTap = { onConfirm() },
                onLongPress = { onDismissGesture() },
            )
        }
    FocusableRow(
        focused = focused,
        shortcutNumber = shortcutNumberFor(index),
        hideShortcutSemantics = true,
        modifier = detectors,
        onClick = null,
    ) {
        NotificationCardContent(item, index, pending, now)
    }
}

@Composable
private fun ColumnScope.NotificationCardContent(
    item: NotificationItem,
    index: Int,
    pending: Boolean,
    now: Long,
) {
    if (pending) {
        Text(
            text = stringResource(R.string.notifications_undo_hint),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.alpha(if (pending) 0.5f else 1f),
    ) {
        NotificationIcon(item)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.appName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.numberedSemantics(index, item.title),
            )
            if (item.body.isNotEmpty()) {
                Text(
                    text = item.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = relativeTimestamp(
                context = LocalContext.current,
                now = now,
                postTime = item.postTime,
            ),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NotificationAccessRow(onRequestAccess: () -> Unit, modifier: Modifier = Modifier) {
    DpadList(
        items = listOf(0),
        keyOf = { it },
        selectedIndex = 0,
        onSelectedIndexChange = {},
        onConfirm = { onRequestAccess() },
        modifier = modifier,
        numberedItems = 1,
        row = { _, focused ->
            val grantLabel = stringResource(R.string.setup_grant_notification)
            FocusableRow(
                focused = focused,
                shortcutNumber = shortcutNumberFor(0),
                hideShortcutSemantics = true,
                modifier = Modifier.testTag("notifications_access_row"),
                onClick = onRequestAccess,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = grantLabel,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.numberedSemantics(0, grantLabel),
                        )
                        Text(
                            text = stringResource(R.string.notifications_no_access),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.setup_pending),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    )
}

@Composable
private fun NotificationIcon(item: NotificationItem) {
    val fallback = item.appName.take(1).uppercase()
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = remember(item.bitmap) { item.bitmap?.asImageBitmap() }
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimaryContainer),
            )
        } else {
            Text(
                text = fallback,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}
