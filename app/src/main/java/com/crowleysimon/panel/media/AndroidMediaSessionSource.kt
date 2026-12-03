package com.crowleysimon.panel.media

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import com.crowleysimon.panel.notifications.NotificationListener
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class AndroidMediaSessionSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaSessionSource {

    private val _nowPlaying = MutableStateFlow<NowPlayingState?>(null)
    override val nowPlaying: StateFlow<NowPlayingState?> = _nowPlaying.asStateFlow()

    private val listenerComponent = ComponentName(context, NotificationListener::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mediaSessionManager: MediaSessionManager?
        get() = context.getSystemService(MediaSessionManager::class.java)

    private var observing = false
    private var activeControllers: List<MediaController> = emptyList()
    private val registeredCallbacks = mutableListOf<Pair<MediaController, MediaController.Callback>>()

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            updateControllers(controllers.orEmpty())
        }

    override fun start() {
        val manager = mediaSessionManager
        if (manager == null) {
            clear()
            return
        }
        if (!observing) {
            try {
                manager.addOnActiveSessionsChangedListener(
                    sessionsChangedListener,
                    listenerComponent,
                    mainHandler,
                )
                observing = true
            } catch (_: SecurityException) {
                clear()
                return
            }
        }
        refresh()
    }

    override fun stop() {
        if (observing) {
            runCatching {
                mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
            }
            observing = false
        }
        unregisterCallbacks()
    }

    override fun refresh() {
        val manager = mediaSessionManager
        if (manager == null) {
            clear()
            return
        }
        val controllers = try {
            manager.getActiveSessions(listenerComponent).orEmpty()
        } catch (_: SecurityException) {
            clear()
            return
        }
        updateControllers(controllers)
    }

    override fun togglePlayPause() {
        val controller = bestController() ?: return
        val isPlaying = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        if (isPlaying) {
            controller.transportControls.pause()
        } else {
            controller.transportControls.play()
        }
    }

    override fun skipBack() {
        val controller = bestController() ?: return
        val actions = controller.playbackState?.actions ?: 0L
        when (resolveSkipBack(actions)) {
            SkipBackAction.REWIND -> controller.transportControls.rewind()
            SkipBackAction.PREVIOUS -> controller.transportControls.skipToPrevious()
        }
    }

    override fun skipForward() {
        val controller = bestController() ?: return
        val actions = controller.playbackState?.actions ?: 0L
        when (resolveSkipForward(actions)) {
            SkipForwardAction.FAST_FORWARD -> controller.transportControls.fastForward()
            SkipForwardAction.NEXT -> controller.transportControls.skipToNext()
        }
    }

    override fun openPlayer() {
        val controller = bestController() ?: return
        val sessionActivity = controller.sessionActivity
        if (sessionActivity != null) {
            val options = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                )
                .toBundle()
            val sent = runCatching {
                sessionActivity.send(context, 0, null, null, null, null, options)
            }.isSuccess
            if (sent) return
        }
        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(controller.packageName)
            ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            ?: return
        runCatching { context.startActivity(launchIntent) }
    }

    private fun updateControllers(controllers: List<MediaController>) {
        unregisterCallbacks()
        activeControllers = controllers
        controllers.forEach { controller ->
            val callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
                override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
                override fun onSessionDestroyed() = refresh()
            }
            runCatching {
                controller.registerCallback(callback, mainHandler)
                registeredCallbacks += controller to callback
            }
        }
        publish()
    }

    private fun publish() {
        _nowPlaying.value = selectNowPlaying(activeControllers.map { it.toSnapshot() })
    }

    private fun bestController(): MediaController? {
        val index = selectBestSessionIndex(activeControllers.map { it.toSnapshot() }) ?: return null
        return activeControllers.getOrNull(index)
    }

    private fun clear() {
        unregisterCallbacks()
        activeControllers = emptyList()
        _nowPlaying.value = null
    }

    private fun unregisterCallbacks() {
        registeredCallbacks.forEach { (controller, callback) ->
            runCatching { controller.unregisterCallback(callback) }
        }
        registeredCallbacks.clear()
    }

    private fun MediaController.toSnapshot(): MediaSessionSnapshot {
        val meta = metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        val subtitle = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        val pb = playbackState
        return MediaSessionSnapshot(
            playbackState = pb?.state ?: PlaybackState.STATE_NONE,
            title = title,
            subtitle = subtitle,
            packageName = packageName,
            actions = pb?.actions ?: 0L,
        )
    }
}
