package com.crowleysimon.panel.media

import android.media.session.PlaybackState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow

/** Snapshot of the currently active media session surfaced in the Notifications page. */
data class NowPlayingState(
    val title: String,
    val subtitle: String?,
    val isPlaying: Boolean,
    val packageName: String,
)

/**
 * Pure, framework-free projection of a [android.media.session.MediaController]
 * so session selection and transport-action decisions are unit-testable without
 * mocking Binder controllers.
 */
data class MediaSessionSnapshot(
    val playbackState: Int,
    val title: String?,
    val subtitle: String?,
    val packageName: String,
    val actions: Long = 0L,
)

enum class SkipBackAction { REWIND, PREVIOUS }

enum class SkipForwardAction { FAST_FORWARD, NEXT }

fun resolveSkipBack(actions: Long): SkipBackAction =
    if ((actions and PlaybackState.ACTION_REWIND) != 0L) {
        SkipBackAction.REWIND
    } else {
        SkipBackAction.PREVIOUS
    }

fun resolveSkipForward(actions: Long): SkipForwardAction =
    if ((actions and PlaybackState.ACTION_FAST_FORWARD) != 0L) {
        SkipForwardAction.FAST_FORWARD
    } else {
        SkipForwardAction.NEXT
    }

/**
 * Picks the best active session index: prefers [PlaybackState.STATE_PLAYING],
 * then [PlaybackState.STATE_PAUSED] / [PlaybackState.STATE_BUFFERING], ignoring
 * stopped/none/other states or entries without a non-blank title.
 */
fun selectBestSessionIndex(sessions: List<MediaSessionSnapshot>): Int? {
    var bestIndex: Int? = null
    var bestPriority = Int.MAX_VALUE
    sessions.forEachIndexed { index, session ->
        if (session.title.isNullOrBlank()) return@forEachIndexed
        val priority = when (session.playbackState) {
            PlaybackState.STATE_PLAYING -> 0
            PlaybackState.STATE_PAUSED, PlaybackState.STATE_BUFFERING -> 1
            else -> return@forEachIndexed
        }
        if (priority < bestPriority) {
            bestPriority = priority
            bestIndex = index
        }
    }
    return bestIndex
}

fun selectNowPlaying(sessions: List<MediaSessionSnapshot>): NowPlayingState? {
    val index = selectBestSessionIndex(sessions) ?: return null
    val chosen = sessions[index]
    val title = chosen.title?.trim().orEmpty()
    if (title.isEmpty()) return null
    val subtitle = chosen.subtitle?.trim()?.takeIf { it.isNotEmpty() }
    return NowPlayingState(
        title = title,
        subtitle = subtitle,
        isPlaying = chosen.playbackState == PlaybackState.STATE_PLAYING,
        packageName = chosen.packageName,
    )
}

interface MediaSessionSource {
    val nowPlaying: StateFlow<NowPlayingState?>
    fun start()
    fun stop()
    fun refresh()
    fun togglePlayPause()
    fun skipBack()
    fun skipForward()
    fun openPlayer()
}

@Singleton
class NowPlayingController @Inject constructor(
    private val source: MediaSessionSource,
) {
    val state: StateFlow<NowPlayingState?> = source.nowPlaying

    fun onStart() = source.start()
    fun onStop() = source.stop()
    fun refresh() = source.refresh()
    fun togglePlayPause() = source.togglePlayPause()
    fun skipBack() = source.skipBack()
    fun skipForward() = source.skipForward()
    fun openPlayer() = source.openPlayer()
}
