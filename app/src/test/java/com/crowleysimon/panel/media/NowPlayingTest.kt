package com.crowleysimon.panel.media

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowMediaSessionManager

@RunWith(RobolectricTestRunner::class)
class NowPlayingTest {

    @Test
    fun prefersPlayingOverPausedAndBuffering() {
        val sessions = listOf(
            MediaSessionSnapshot(
                playbackState = PlaybackState.STATE_PAUSED,
                title = "Paused Episode",
                subtitle = "Show A",
                packageName = "com.example.paused",
            ),
            MediaSessionSnapshot(
                playbackState = PlaybackState.STATE_BUFFERING,
                title = "Buffering Track",
                subtitle = "Artist B",
                packageName = "com.example.buffering",
            ),
            MediaSessionSnapshot(
                playbackState = PlaybackState.STATE_PLAYING,
                title = "Playing Episode",
                subtitle = "Podcast Show",
                packageName = "com.crowleysimon.podcasts",
            ),
        )

        val chosen = selectNowPlaying(sessions)
        assertNotNull(chosen)
        assertEquals("Playing Episode", chosen!!.title)
        assertEquals("Podcast Show", chosen.subtitle)
        assertTrue(chosen.isPlaying)
        assertEquals("com.crowleysimon.podcasts", chosen.packageName)
    }

    @Test
    fun fallsBackToPausedOrBufferingWhenNothingPlaying() {
        val sessions = listOf(
            MediaSessionSnapshot(
                playbackState = PlaybackState.STATE_STOPPED,
                title = "Stopped Track",
                subtitle = "Old",
                packageName = "com.example.stopped",
            ),
            MediaSessionSnapshot(
                playbackState = PlaybackState.STATE_PAUSED,
                title = "Paused Episode",
                subtitle = "  Show Name  ",
                packageName = "com.crowleysimon.podcasts",
            ),
        )

        val chosen = selectNowPlaying(sessions)
        assertNotNull(chosen)
        assertEquals("Paused Episode", chosen!!.title)
        assertEquals("Show Name", chosen.subtitle)
        assertFalse(chosen.isPlaying)
    }

    @Test
    fun ignoresStoppedNoneAndBlankTitleSessions() {
        val sessions = listOf(
            MediaSessionSnapshot(
                playbackState = PlaybackState.STATE_STOPPED,
                title = "Stopped",
                subtitle = null,
                packageName = "com.example.a",
            ),
            MediaSessionSnapshot(
                playbackState = PlaybackState.STATE_NONE,
                title = "None",
                subtitle = null,
                packageName = "com.example.b",
            ),
            MediaSessionSnapshot(
                playbackState = PlaybackState.STATE_PLAYING,
                title = "   ",
                subtitle = "Has artist only",
                packageName = "com.example.c",
            ),
        )

        assertNull(selectNowPlaying(sessions))
    }

    @Test
    fun skipActionsPreferRewindAndFastForwardWhenSupported() {
        assertEquals(
            SkipBackAction.REWIND,
            resolveSkipBack(PlaybackState.ACTION_REWIND or PlaybackState.ACTION_SKIP_TO_PREVIOUS),
        )
        assertEquals(
            SkipBackAction.PREVIOUS,
            resolveSkipBack(PlaybackState.ACTION_SKIP_TO_PREVIOUS),
        )
        assertEquals(
            SkipForwardAction.FAST_FORWARD,
            resolveSkipForward(PlaybackState.ACTION_FAST_FORWARD or PlaybackState.ACTION_SKIP_TO_NEXT),
        )
        assertEquals(
            SkipForwardAction.NEXT,
            resolveSkipForward(PlaybackState.ACTION_SKIP_TO_NEXT),
        )
    }

    @Test
    @Config(shadows = [ThrowingMediaSessionManagerShadow::class])
    fun androidSourceReturnsNullGracefullyOnSecurityException() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val source = AndroidMediaSessionSource(context)
        source.start()
        assertNull(source.nowPlaying.value)
        source.refresh()
        assertNull(source.nowPlaying.value)
        source.stop()
    }

    @Test
    fun androidSourceHandlesMissingMediaSessionManagerGracefully() {
        val base: Context = ApplicationProvider.getApplicationContext()
        val noMediaContext = object : ContextWrapper(base) {
            override fun getSystemService(name: String): Any? =
                if (name == Context.MEDIA_SESSION_SERVICE) null else super.getSystemService(name)
        }
        val source = AndroidMediaSessionSource(noMediaContext)
        source.start()
        assertNull(source.nowPlaying.value)
        source.togglePlayPause()
        source.skipBack()
        source.skipForward()
        source.openPlayer()
        source.stop()
    }

    @Implements(MediaSessionManager::class)
    class ThrowingMediaSessionManagerShadow : ShadowMediaSessionManager() {
        @Implementation
        override fun getActiveSessions(notificationListener: ComponentName?): List<MediaController> {
            throw SecurityException("Missing notification listener permission")
        }

        @Implementation
        override fun addOnActiveSessionsChangedListener(
            sessionListener: MediaSessionManager.OnActiveSessionsChangedListener,
            notificationListener: ComponentName?,
            handler: android.os.Handler?,
        ) {
            throw SecurityException("Missing notification listener permission")
        }
    }
}
