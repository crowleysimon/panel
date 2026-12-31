package com.crowleysimon.panel.panel

import android.app.ActivityOptions
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.crowleysimon.panel.R
import com.crowleysimon.panel.key.KeyDecision
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.key.UNSET_KEY_CODE
import com.crowleysimon.panel.key.decideKey
import com.crowleysimon.panel.media.NowPlayingController
import com.crowleysimon.panel.notifications.NotificationListener
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.notifications.OpenResult
import com.crowleysimon.panel.notifications.attemptOpen
import com.crowleysimon.panel.notifications.listenerEnabled
import com.crowleysimon.panel.settings.GrantStatus
import com.crowleysimon.panel.settings.GrantTarget
import com.crowleysimon.panel.settings.HintBarStyle
import com.crowleysimon.panel.settings.JumpTarget
import com.crowleysimon.panel.settings.PermissionChecker
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.SettingsController
import com.crowleysimon.panel.settings.SettingsEffect
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.ThemeMode
import com.crowleysimon.panel.settings.grantAction
import com.crowleysimon.panel.settings.launchOpensSetup
import com.crowleysimon.panel.setup.SetupOutcome
import com.crowleysimon.panel.state.PanelPage
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.panel.settings.toFamily
import com.crowleysimon.panel.ui.PanelRoot
import com.crowleysimon.panel.ui.PanelViewModel
import com.crowleysimon.panel.ui.nav.AppController
import com.crowleysimon.panel.ui.nav.HardwareKey
import com.crowleysimon.panel.ui.nav.Navigator
import com.crowleysimon.panel.ui.nav.Screen
import com.crowleysimon.panel.ui.screens.settings.SettingsViewModel
import com.crowleysimon.panel.ui.screens.setup.SetupViewModel
import com.crowleysimon.panel.ui.theme.SettingsTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@AndroidEntryPoint
class PanelActivity : AppCompatActivity() {

    private lateinit var navigator: Navigator
    private lateinit var controller: AppController
    private val panelViewModel: PanelViewModel by viewModels()
    private val setupViewModel: SetupViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    @Inject
    lateinit var settingsController: SettingsController

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var permissionChecker: PermissionChecker

    @Inject
    lateinit var nowPlayingController: NowPlayingController

    private var grantStatus: GrantStatus by mutableStateOf(
        GrantStatus(false, false, false, false),
    )

    /**
     * The night mode this instance last applied, so a re-emission of the store's
     * value (or the null placeholder) cannot repeat or precede the real write.
     */
    private var appliedNightMode: Int? = null

    private var pendingOpenCheck: Job? = null

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            settingsController.refresh()
        }
    }

    private val brightnessObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            settingsController.refresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installImmersiveMode()
        navigator = Navigator.restore(savedInstanceState)
        controller = AppController(navigator) { panelViewModel.flip() }
        panelViewModel.onCreate()
        restorePage(savedInstanceState)
        // A fresh launcher entry opens Setup while any grant is missing; once
        // onboarding is complete, tapping Panel in the launcher opens the panel
        // directly (Setup stays reachable from Settings -> Open panel setup).
        if (
            launchOpensSetup(
                fromLauncher = intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true,
                restored = savedInstanceState != null,
                grants = permissionChecker.check(),
            )
        ) {
            navigator.push(Screen.Setup)
        }
        registerSystemObservers()

        setContent {
            val hintBarStyle by settingsStore.hintBarStyle.collectAsState(
                initial = HintBarStyle.DEFAULT,
            )
            val themeMode: ThemeMode? by settingsStore.themeMode.collectAsState(initial = null)
            val themeWritePending by settingsViewModel.themeWritesPending.collectAsState()
            // Apply external durable changes directly, but never recreate in the middle of
            // this screen's write: DataStore emits before its family mirror result arrives.
            // Errors are saved by SettingsViewModel so any resulting recreation retains them.
            // Apply only the store's first real value. The old SYSTEM placeholder write
            // ran before the store loaded, so every creation bounced a persisted LIGHT
            // through MODE_NIGHT_AUTO and back, relaunching the panel until force-stop
            // (0006). The effect waits for the store instead, and the last-applied
            // guard keeps a repeat emission from writing the same mode again.
            LaunchedEffect(themeMode, themeWritePending) {
                if (themeWritePending) return@LaunchedEffect
                val mode = themeMode ?: return@LaunchedEffect
                val nightMode = mode.toUiNightMode()
                if (nightMode == appliedNightMode) return@LaunchedEffect
                appliedNightMode = nightMode
                getSystemService(android.app.UiModeManager::class.java)
                    .setApplicationNightMode(nightMode)
            }
            CompositionLocalProvider(LocalFamilyHintBarStyle provides hintBarStyle.toFamily()) {
                SettingsTheme(darkTheme = isSystemInDarkTheme()) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        val panel by panelViewModel.state.collectAsState()
                        val now by panelViewModel.now.collectAsState()
                        val items by repository.items.collectAsState()
                        val notificationsAvailable by repository.snapshotAvailable.collectAsState()
                        val pending by repository.pendingDismissals.collectAsState()
                        val sections by settingsController.sections.collectAsState()
                        val nowPlaying by nowPlayingController.state.collectAsState()

                        PanelRoot(
                            navigator = navigator,
                            controller = controller,
                            panel = panel,
                            now = now,
                            notifications = items,
                            snapshotAvailable = notificationsAvailable,
                            pendingKeys = pending,
                            accessGranted = grantStatus.notificationAccess,
                            sections = sections,
                            onOpenNotification = { openNotification(it.key) },
                            onDismissRequest = { repository.dismiss(it.key) },
                            onUndoRequest = { repository.undoDismiss(it.key) },
                            onRowAction = ::handleRowAction,
                            onSetupOutcome = ::handleSetupOutcome,
                            onJump = ::handleJump,
                            onRequestNotificationAccess = {
                                panelViewModel.markOwnJump()
                                openGrant(GrantTarget.NOTIFICATION_LISTENER)
                            },
                            nowPlaying = nowPlaying,
                            onTogglePlayPause = { nowPlayingController.togglePlayPause() },
                            onSkipBack = { nowPlayingController.skipBack() },
                            onSkipForward = { nowPlayingController.skipForward() },
                            onOpenPlayer = { nowPlayingController.openPlayer() },
                        )
                    }
                }
            }
        }
    }

    /**
     * While a button is being learned the accessibility service records the press
     * and lets it through. Nothing else may act on that same press: KEYCODE_ENTER
     * (the F25 panel button) would otherwise confirm the focused learning row,
     * stopping the session — or saving before the recorded key has recomposed.
     * Control keys (d-pad, OK, Back, Home, volume) keep their normal UI meaning.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val learning = KeyLearningState.learning.value
        if (decideKey(event.keyCode, UNSET_KEY_CODE, learning) is KeyDecision.Record) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** Family intake: the panel key map is handled once, here (gate lives in handleKey). */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount == 0) {
            when (keyCode) {
                KeyEvent.KEYCODE_CALL -> {
                    controller.handleKey(HardwareKey.Call)
                    return true
                }

                KeyEvent.KEYCODE_STAR -> {
                    controller.handleKey(HardwareKey.Star)
                    return true
                }

                KeyEvent.KEYCODE_POUND -> {
                    controller.handleKey(HardwareKey.Pound)
                    return true
                }

                KeyEvent.KEYCODE_0 -> {
                    val pending = repository.pendingDismissals.value
                    if (navigator.current == Screen.Panel &&
                        panelViewModel.state.value.page == PanelPage.NOTIFICATIONS &&
                        pending.isNotEmpty()
                    ) {
                        val key = repository.items.value.firstOrNull { it.key in pending }?.key
                            ?: pending.first()
                        repository.undoDismiss(key)
                        return true
                    }
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        navigator.popToRoot()
        panelViewModel.onNewIntent()
    }

    override fun onStart() {
        super.onStart()
        settingsController.onStart()          // torch callback in, refreshes rows
        nowPlayingController.onStart()
    }

    override fun onResume() {
        super.onResume()
        panelViewModel.onResume()
        setupViewModel.refreshGrants()
        grantStatus = permissionChecker.check()
        requestNotificationRebind()
        nowPlayingController.refresh()
    }

    override fun onPause() {
        pendingOpenCheck?.cancel()
        pendingOpenCheck = null
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        navigator.saveTo(outState)
        outState.putString(STATE_PAGE, panelViewModel.state.value.page.name)
    }

    /** Adopts the root page the session saved before process death or recreation. */
    private fun restorePage(state: Bundle?) {
        val name = state?.getString(STATE_PAGE) ?: return
        PanelPage.entries.firstOrNull { it.name == name }?.let(panelViewModel::restorePage)
    }

    override fun onStop() {
        // The real background transition resets the session. A singleTask relaunch
        // of a visible panel only pauses (onPause -> onNewIntent -> onResume), so
        // the page survives there and the new intent flips it. A configuration
        // change recreates this instance with its state saved and restored
        // (family §2), so the reset must not drop the session it is about to save.
        // The machine's reset step is still named onPause; only its call site moves.
        if (!isChangingConfigurations) {
            val ownJump = panelViewModel.state.value.ownJumpPending
            panelViewModel.onPause()
            // Wave-1 semantics: a non-own-jump interruption drops pushed screens, so the
            // machine's page reset and the navigator stack stay in agreement. Own jumps
            // (external Settings) keep the stack so returning lands where the user was.
            if (!ownJump) navigator.popToRoot()
        }
        nowPlayingController.onStop()
        settingsController.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(systemReceiver)
        contentResolver.unregisterContentObserver(brightnessObserver)
        super.onDestroy()
    }

    /**
     * Edge-to-edge with the status bar kept visible: PanelRoot pads the header by
     * safeDrawing, so it clears the bar. Only the navigation bar stays transient.
     * The status-bar icons follow the active (application) night mode so they stay
     * legible on the panel's background.
     */
    @Suppress("DEPRECATION")
    private fun installImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // The DayNight theme paints the bar with an opaque brand colour. Edge-to-edge
        // content draws behind it, so leaving that colour would put the light-mode
        // dark glyphs on purple. A transparent bar lets the panel canvas itself sit
        // behind the glyphs in both themes.
        window.statusBarColor = Color.TRANSPARENT
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.show(WindowInsetsCompat.Type.statusBars())
        controller.hide(WindowInsetsCompat.Type.navigationBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        val nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        controller.isAppearanceLightStatusBars = nightMode != Configuration.UI_MODE_NIGHT_YES
    }

    private fun registerSystemObservers() {
        val filter = IntentFilter().apply {
            // @UnsupportedAppUsage constant AudioManager.VOLUME_CHANGED_ACTION (verified in AOSP).
            addAction("android.media.VOLUME_CHANGED_ACTION")
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        }
        registerReceiver(systemReceiver, filter)
        contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),
            false,
            brightnessObserver,
        )
    }

    private fun requestNotificationRebind() {
        // @hide constant Settings.Secure.ENABLED_NOTIFICATION_LISTENERS (verified in AOSP).
        val listeners = Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners",
        )
        if (listenerEnabled(listeners, packageName)) {
            NotificationListenerService.requestRebind(
                ComponentName(this, NotificationListener::class.java),
            )
        }
    }

    private fun openNotification(key: String) {
        pendingOpenCheck?.cancel()
        pendingOpenCheck = null
        val pendingIntent = repository.itemForKey(key)?.contentIntent
        if (pendingIntent == null) {
            Toast.makeText(this, R.string.msg_cannot_open, Toast.LENGTH_SHORT).show()
            return
        }
        val options = ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
            )
            .toBundle()
        val result = attemptOpen {
            pendingIntent.send(this, 0, null, null, null, null, options)
        }
        if (result is OpenResult.Failed) {
            Toast.makeText(this, R.string.msg_cannot_open, Toast.LENGTH_SHORT).show()
            return
        }
        pendingOpenCheck = lifecycleScope.launch {
            delay(OPEN_CHECK_DELAY_MS)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                Toast.makeText(this@PanelActivity, R.string.msg_cannot_open, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun handleRowAction(action: RowAction) {
        when (val effect = settingsController.perform(action)) {
            SettingsEffect.None -> Unit

            SettingsEffect.OpenDndGrant -> {
                panelViewModel.markOwnJump()
                openGrant(GrantTarget.DND)
            }

            SettingsEffect.OpenWriteSettingsGrant -> {
                panelViewModel.markOwnJump()
                openGrant(GrantTarget.WRITE_SETTINGS)
            }

            is SettingsEffect.OpenJump -> handleJump(effect.target)

            is SettingsEffect.ShowToast ->
                Toast.makeText(this, effect.message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleJump(target: JumpTarget) {
        panelViewModel.markOwnJump()
        if (!settingsController.openJump(target)) {
            panelViewModel.clearOwnJump()
            Toast.makeText(this, R.string.msg_no_settings_page, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleSetupOutcome(outcome: SetupOutcome) {
        when (outcome) {
            SetupOutcome.None -> Unit

            is SetupOutcome.OpenGrant -> {
                panelViewModel.markOwnJump()      // returning lands back on Setup
                openGrant(outcome.target)
            }

            SetupOutcome.StartLearning -> setupViewModel.startLearning()

            is SetupOutcome.SaveLearning -> setupViewModel.saveLearning(outcome.keyCode)

            SetupOutcome.StopLearning -> setupViewModel.stopLearning()
        }
    }

    private fun openGrant(target: GrantTarget) {
        try {
            val intent = Intent(grantAction(target)).apply {
                if (target == GrantTarget.WRITE_SETTINGS) {
                    data = "package:$packageName".toUri()
                }
            }
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w("PanelActivity", "Grant activity not found for $target", e)
            panelViewModel.clearOwnJump()
            Toast.makeText(this, R.string.msg_no_settings_page, Toast.LENGTH_SHORT).show()
        }
    }
}

/** Saved-state key for the panel's active root page (family §2). */
private const val STATE_PAGE = "panel.page"

/** Grace period after [PendingIntent.send] for AMS to pause the panel before toasting failure. */
internal const val OPEN_CHECK_DELAY_MS = 400L
