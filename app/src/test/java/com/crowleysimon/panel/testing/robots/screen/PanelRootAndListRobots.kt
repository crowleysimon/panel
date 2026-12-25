package com.crowleysimon.panel.testing.robots.screen

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.SettingsSection
import com.crowleysimon.panel.state.PanelUiState
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.robots.ScreenRobot
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.panel.ui.PanelRoot
import com.crowleysimon.panel.ui.nav.Navigator

class PanelRootRobot(harness: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(harness) {
    fun show(
        navigator: Navigator,
        onFlip: () -> Unit,
        panel: PanelUiState,
        notifications: List<NotificationItem>,
        pendingKeys: Set<String>,
        accessGranted: Boolean,
        sections: List<SettingsSection>,
        onOpen: (NotificationItem) -> Unit,
        onDismiss: (NotificationItem) -> Unit,
        onUndo: (NotificationItem) -> Unit,
        onRowAction: (RowAction) -> Unit,
        onGrant: () -> Unit,
    ) {
        driver.setContent {
            MaterialTheme {
                PanelRoot(
                    navigator = navigator,
                    controller = com.crowleysimon.panel.ui.nav.AppController(navigator, onFlip),
                    panel = panel,
                    now = 1_700_000_000_000L,
                    notifications = notifications,
                    snapshotAvailable = true,
                    pendingKeys = pendingKeys,
                    accessGranted = accessGranted,
                    sections = sections,
                    onOpenNotification = onOpen,
                    onDismissRequest = onDismiss,
                    onUndoRequest = onUndo,
                    onRowAction = onRowAction,
                    onSetupOutcome = {},
                    onJump = {},
                    onRequestNotificationAccess = onGrant,
                )
            }
        }
    }

    fun showChangingAccess(
        navigator: Navigator,
        onFlip: () -> Unit,
        notifications: State<List<NotificationItem>>,
        accessGranted: State<Boolean>,
        onOpen: (NotificationItem) -> Unit,
        onDismiss: (NotificationItem) -> Unit,
        onUndo: (NotificationItem) -> Unit,
        onGrant: () -> Unit,
    ) {
        driver.setContent {
            MaterialTheme {
                PanelRoot(
                    navigator = navigator,
                    controller = com.crowleysimon.panel.ui.nav.AppController(navigator, onFlip),
                    panel = PanelUiState(page = com.crowleysimon.panel.state.PanelPage.NOTIFICATIONS, visible = true),
                    now = 1_700_000_000_000L,
                    notifications = notifications.value,
                    pendingKeys = emptySet(),
                    accessGranted = accessGranted.value,
                    sections = emptyList(),
                    onOpenNotification = onOpen,
                    onDismissRequest = onDismiss,
                    onUndoRequest = onUndo,
                    onRowAction = {},
                    onSetupOutcome = {},
                    onJump = {},
                    onRequestNotificationAccess = onGrant,
                )
            }
        }
    }

    fun awaitListFocused(tag: String) {
        driver.withCompose { awaitListFocus(tag) }
    }
}

class DpadFocusRobot(harness: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(harness) {
    fun show(requester: FocusRequester, autoFocus: Boolean) {
        driver.setContent {
            DpadList(
                items = listOf("one", "two"),
                keyOf = { it },
                selectedIndex = 0,
                onSelectedIndexChange = {},
                onConfirm = {},
                autoFocus = autoFocus,
                focusRequester = requester,
            ) { item, focused ->
                Text(if (focused) "$item focused" else item)
            }
        }
    }

    fun showInitiallyStale(selectedIndex: Int, onSelected: (Int) -> Unit) {
        driver.setContent {
            DpadList(
                items = listOf("a", "b"),
                keyOf = { it },
                selectedIndex = selectedIndex,
                onSelectedIndexChange = onSelected,
                onConfirm = {},
            ) { item, _ -> Text(item) }
        }
    }

    fun showNumbers(onConfirm: (String) -> Unit) {
        driver.setContent {
            DpadList(
                items = listOf("one", "two", "three"),
                keyOf = { it },
                selectedIndex = 0,
                onSelectedIndexChange = {},
                onConfirm = onConfirm,
                numberedItems = 2,
            ) { item, _ -> Text(item) }
        }
    }

    fun showWrapping(items: List<String>, wrapUp: Boolean = true, selectable: (String) -> Boolean = { true }) {
        driver.setContent {
            var selected by remember { mutableIntStateOf(0) }
            DpadList(
                items = items,
                keyOf = { it },
                selectedIndex = selected,
                onSelectedIndexChange = { selected = it },
                onConfirm = {},
                wrapUp = wrapUp,
                isSelectable = selectable,
            ) { item, focused ->
                Text(if (focused) "$item focused" else item)
            }
        }
    }
}
