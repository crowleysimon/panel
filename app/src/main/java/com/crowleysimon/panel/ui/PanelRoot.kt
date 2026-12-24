package com.crowleysimon.panel.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import com.crowleysimon.panel.R
import com.crowleysimon.panel.media.NowPlayingState
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.settings.ChoiceRow
import com.crowleysimon.panel.settings.JumpTarget
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.SettingsSection
import com.crowleysimon.panel.settings.SliderRow
import com.crowleysimon.panel.settings.ToggleRow
import com.crowleysimon.panel.panel.KeyOutcome
import com.crowleysimon.panel.panel.PageAction
import com.crowleysimon.panel.panel.PanelKey
import com.crowleysimon.panel.panel.settingsKeyHandler
import com.crowleysimon.panel.setup.SetupOutcome
import com.crowleysimon.panel.state.PanelPage
import com.crowleysimon.panel.state.PanelUiState
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.panel.ui.nav.AppController
import com.crowleysimon.panel.ui.nav.HardwareKey
import com.crowleysimon.panel.ui.nav.Navigator
import com.crowleysimon.panel.ui.nav.Screen
import com.crowleysimon.panel.ui.nav.saveKey
import com.crowleysimon.panel.ui.screens.notifications.NOW_PLAYING_ROW_KEY
import com.crowleysimon.panel.ui.screens.notifications.NotificationsBody
import com.crowleysimon.panel.ui.screens.quicksettings.QuickSettingsBody
import com.crowleysimon.panel.ui.screens.settings.SettingsScreen
import com.crowleysimon.panel.ui.screens.setup.SetupScreen
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun PanelRoot(
    navigator: Navigator,
    controller: AppController,
    panel: PanelUiState,
    now: Long,
    notifications: List<NotificationItem>,
    pendingKeys: Set<String>,
    accessGranted: Boolean,
    sections: List<SettingsSection>,
    onOpenNotification: (NotificationItem) -> Unit,
    onDismissRequest: (NotificationItem) -> Unit,
    onUndoRequest: (NotificationItem) -> Unit,
    onRowAction: (RowAction) -> Unit,
    onSetupOutcome: (SetupOutcome) -> Unit,
    onJump: (JumpTarget) -> Unit,
    onRequestNotificationAccess: () -> Unit,
    modifier: Modifier = Modifier,
    nowPlaying: NowPlayingState? = null,
    onTogglePlayPause: () -> Unit = {},
    onSkipBack: () -> Unit = {},
    onSkipForward: () -> Unit = {},
    onOpenPlayer: () -> Unit = {},
    snapshotAvailable: Boolean = true,
) {
    BackHandler(enabled = navigator.canGoBack) { navigator.pop() }

    // Selection lives here, root-local: panel keys are session chrome, not nav state.
    // The focused notification is tracked by its stable key as well as its row: the
    // listener rewrites the list at any moment, and an index alone would silently
    // slide the ring onto a different notification when a row arrives above it.
    var notificationsIndex by rememberSaveable("notifications-index") { mutableIntStateOf(0) }
    var notificationsKey by rememberSaveable("notifications-key") { mutableStateOf<String?>(null) }
    var settingsIndex by rememberSaveable("settings-index") { mutableIntStateOf(0) }

    val notificationRowKeys: List<String> = buildList {
        if (nowPlaying != null) add(NOW_PLAYING_ROW_KEY)
        notifications.forEach { add(it.key) }
    }

    // Re-resolve the focused notification whenever the live list changes, so an
    // insertion or removal above it cannot move the ring. The index clamps only
    // when the key itself is gone; the clamped row then takes over the key.
    LaunchedEffect(notificationRowKeys, notificationsKey) {
        val tracked = notificationsKey
            ?: notificationRowKeys.getOrNull(notificationsIndex)
            ?: return@LaunchedEffect
        val resolved = notificationRowKeys.indexOfFirst { it == tracked }
        val next = when {
            resolved >= 0 -> resolved
            notificationRowKeys.isEmpty() -> 0
            else -> notificationsIndex.coerceIn(0, notificationRowKeys.lastIndex)
        }
        notificationsIndex = next
        notificationsKey = notificationRowKeys.getOrNull(next)
    }

    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val stateHolder = rememberSaveableStateHolder()

    // Edge-to-edge is enabled in PanelActivity; pad the content once at the
    // root so screens stay inside the status bar, side cutouts and the top of
    // the screen. The bottom (navigation bar) inset is left to the HintBar,
    // whose background owns it so its colour runs all the way down to the
    // bottom of the screen; the Surface stays full-bleed so the bars show the
    // theme background.
    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            ),
    ) {
        AnimatedContent(
            targetState = navigator.current,
            transitionSpec = {
                (slideInHorizontally(animationSpec = spatial) { it / 6 } +
                    fadeIn(animationSpec = effects)).togetherWith(
                    slideOutHorizontally(animationSpec = spatial) { -it / 6 } +
                        fadeOut(animationSpec = effects),
                )
            },
            label = "screen",
        ) { screen ->
            stateHolder.SaveableStateProvider(screen.saveKey()) {
                when (screen) {
                    Screen.Panel -> PanelBranch(
                        panel = panel,
                        now = now,
                        notifications = notifications,
                        snapshotAvailable = snapshotAvailable,
                        pendingKeys = pendingKeys,
                        accessGranted = accessGranted,
                        sections = sections,
                        nowPlaying = nowPlaying,
                        notificationsIndex = notificationsIndex,
                        onMoveNotifications = { index ->
                            notificationsIndex = index
                            notificationsKey = notificationRowKeys.getOrNull(index)
                        },
                        settingsIndex = settingsIndex,
                        onMoveSettings = { settingsIndex = it },
                        onOpenNotification = onOpenNotification,
                        onDismissRequest = onDismissRequest,
                        onUndoRequest = onUndoRequest,
                        onRowAction = onRowAction,
                        onRequestNotificationAccess = onRequestNotificationAccess,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipBack = onSkipBack,
                        onSkipForward = onSkipForward,
                        onOpenPlayer = onOpenPlayer,
                        controller = controller,
                    )

                    Screen.Settings -> SettingsScreen(
                        navigator = navigator,
                        controller = controller,
                        onJump = onJump,
                    )

                    Screen.Setup -> SetupScreen(
                        controller = controller,
                        onSetupOutcome = onSetupOutcome,
                    )
                }
            }
        }
    }
}

@Composable
private fun PanelBranch(
    panel: PanelUiState,
    now: Long,
    notifications: List<NotificationItem>,
    snapshotAvailable: Boolean,
    pendingKeys: Set<String>,
    accessGranted: Boolean,
    sections: List<SettingsSection>,
    nowPlaying: NowPlayingState?,
    notificationsIndex: Int,
    onMoveNotifications: (Int) -> Unit,
    settingsIndex: Int,
    onMoveSettings: (Int) -> Unit,
    onOpenNotification: (NotificationItem) -> Unit,
    onDismissRequest: (NotificationItem) -> Unit,
    onUndoRequest: (NotificationItem) -> Unit,
    onRowAction: (RowAction) -> Unit,
    onRequestNotificationAccess: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipBack: () -> Unit,
    onSkipForward: () -> Unit,
    onOpenPlayer: () -> Unit,
    controller: AppController,
) {
    val locale = LocalLocale.current.platformLocale
    val focusedNowPlaying = accessGranted && nowPlaying != null && notificationsIndex == 0
    val focusedNotification = if (nowPlaying != null) {
        if (notificationsIndex == 0) null else notifications.getOrNull(notificationsIndex - 1)
    } else {
        notifications.getOrNull(notificationsIndex)
    }
    val focusedNotificationPending =
        focusedNotification?.let { it.key in pendingKeys } == true

    val overrideOwner = remember { Any() }
    SideEffect {
        controller.setKeyOverride(overrideOwner) { key ->
            if (key == HardwareKey.Star && panel.page == PanelPage.NOTIFICATIONS && focusedNowPlaying) {
                onOpenPlayer()
                true
            } else {
                false
            }
        }
    }
    DisposableEffect(overrideOwner) {
        onDispose { controller.clearKeyOverride(overrideOwner) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(
                if (panel.page == PanelPage.NOTIFICATIONS) R.string.title_notifications
                else R.string.title_quick_settings,
            ),
            subtitle = SimpleDateFormat("HH:mm", locale).format(Date(now)),
        )
        Box(Modifier.weight(1f)) {
            when (panel.page) {
                PanelPage.NOTIFICATIONS -> NotificationsBody(
                    items = notifications,
                    snapshotAvailable = snapshotAvailable,
                    selectedIndex = notificationsIndex,
                    pendingKeys = pendingKeys,
                    now = now,
                    accessGranted = accessGranted,
                    onSelectedIndexChange = onMoveNotifications,
                    onOpen = onOpenNotification,
                    onDismiss = onDismissRequest,
                    onUndo = onUndoRequest,
                    onRequestAccess = onRequestNotificationAccess,
                    nowPlaying = nowPlaying,
                    onTogglePlayPause = onTogglePlayPause,
                    onSkipBack = onSkipBack,
                    onSkipForward = onSkipForward,
                    onOpenPlayer = onOpenPlayer,
                )

                PanelPage.QUICK_SETTINGS -> QuickSettingsBody(
                    sections = sections,
                    selectedIndex = settingsIndex,
                    onSelectedIndexChange = onMoveSettings,
                    onRowAction = onRowAction,
                )
            }
        }
        val globalHints = listOf(
            Hint(stringResource(R.string.key_call), stringResource(R.string.common_other_page)) {
                controller.handleKey(HardwareKey.Call)
            },
            Hint("#", stringResource(R.string.common_settings)) {
                controller.handleKey(HardwareKey.Pound)
            },
        )
        val pageHints = when (panel.page) {
            PanelPage.NOTIFICATIONS -> if (focusedNowPlaying) {
                val activeMedia = requireNotNull(nowPlaying)
                listOf(
                    Hint(
                        stringResource(R.string.key_ok),
                        stringResource(
                            if (activeMedia.isPlaying) R.string.now_playing_pause else R.string.now_playing_play,
                        ),
                    ) { onTogglePlayPause() },
                    Hint("←", stringResource(R.string.now_playing_skip_back)) { onSkipBack() },
                    Hint("→", stringResource(R.string.now_playing_skip_forward)) { onSkipForward() },
                    Hint("*", stringResource(R.string.hint_open)) { onOpenPlayer() },
                )
            } else {
                listOfNotNull(
                    when {
                        !accessGranted -> Hint(stringResource(R.string.key_ok), stringResource(R.string.hint_grant)) {
                            onRequestNotificationAccess()
                        }
                        focusedNotification == null || focusedNotificationPending -> null
                        else -> Hint(stringResource(R.string.key_ok), stringResource(R.string.hint_open)) {
                            onOpenNotification(focusedNotification)
                        }
                    },
                    focusedNotification
                        ?.takeIf { accessGranted && !focusedNotificationPending }
                        ?.let { Hint("←", stringResource(R.string.hint_dismiss)) { onDismissRequest(it) } },
                    focusedNotification
                        ?.takeIf { accessGranted && it.key in pendingKeys }
                        ?.let { Hint("→", stringResource(R.string.hint_undo)) { onUndoRequest(it) } },
                )
            }

            PanelPage.QUICK_SETTINGS -> listOfNotNull(
                // Jump rows only respond to OK, so only advertise arrows for
                // the rows that actually step or cycle on Left/Right.
                sections.flatMap { it.rows }
                    .getOrNull(settingsIndex)
                    ?.takeIf { row -> row is SliderRow || row is ToggleRow || row is ChoiceRow }
                    ?.let {
                        Hint("←→", stringResource(R.string.hint_change)) {
                            val rows = sections.flatMap { it.rows }
                            val outcome = settingsKeyHandler(rows, settingsIndex, PanelKey.RIGHT)
                            if (outcome is KeyOutcome.Act && outcome.action is PageAction.Row) {
                                onRowAction(outcome.action.action)
                            }
                        }
                    },
            )
        }
        HintBar(hints = pageHints + globalHints)
    }
}
