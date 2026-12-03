package com.crowleysimon.panel.testing

import com.crowleysimon.panel.media.MediaSessionSource
import com.crowleysimon.panel.media.NowPlayingState
import com.crowleysimon.panel.notifications.NotifOps
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.crowleysimon.panel.settings.AudioOps
import com.crowleysimon.panel.settings.DndOps
import com.crowleysimon.panel.settings.RingerMode
import com.crowleysimon.panel.settings.SystemSettingsOps
import com.crowleysimon.panel.settings.TorchOps
import com.crowleysimon.panel.settings.VolumeStream

// NOTE: kept separate from SettingsControllerTest's private fakes on purpose —
// those carry behaviour knobs (throwOnWrite/writeResult) this graph does not need.

class FakeAudioOps : AudioOps {
    var mode = RingerMode.RING
    val vols = mutableMapOf(
        VolumeStream.MEDIA to 5,
        VolumeStream.CALL to 3,
        VolumeStream.NOTIFICATION to 4,
        VolumeStream.ALARM to 7,
    )
    val maxes = mapOf(
        VolumeStream.MEDIA to 15,
        VolumeStream.CALL to 5,
        VolumeStream.NOTIFICATION to 7,
        VolumeStream.ALARM to 7,
    )
    override fun ringerMode(): RingerMode = mode
    override fun setRingerMode(mode: RingerMode) { this.mode = mode }
    override fun volume(stream: VolumeStream): Int = vols.getValue(stream)
    override fun maxVolume(stream: VolumeStream): Int = maxes.getValue(stream)
    override fun setVolume(stream: VolumeStream, value: Int) { vols[stream] = value }
}

class FakeSystemSettingsOps : SystemSettingsOps {
    var pct = 50
    var writable = true
    var rotate = true
    override fun brightnessPercent(): Int = pct
    override fun setBrightnessPercent(percent: Int): Boolean {
        if (!writable) return false
        pct = percent
        return true
    }
    override fun canWrite(): Boolean = writable
    override fun autoRotate(): Boolean = rotate
    override fun setAutoRotate(enabled: Boolean): Boolean {
        if (!writable) return false
        rotate = enabled
        return true
    }
}

class FakeTorchOps : TorchOps {
    var avail = true
    var on = false
    override fun available(): Boolean = avail
    override fun enabled(): Boolean = on
    override fun setEnabled(enabled: Boolean): Boolean {
        if (!avail) return false
        on = enabled
        return true
    }
    override fun startObserving(onChanged: (Boolean) -> Unit) {}
    override fun stopObserving() {}
}

class FakeDndOps : DndOps {
    var access = true
    var active = false
    override fun granted(): Boolean = access
    override fun enabled(): Boolean = active
    override fun setEnabled(enabled: Boolean): Boolean {
        if (!access) return false
        active = enabled
        return true
    }
}

class FakeNotifOps : NotifOps {
    val cancelled = mutableListOf<String>()
    val snoozed = mutableListOf<String>()
    var refreshes = 0
    var succeed = true

    override fun cancel(key: String): Boolean {
        if (!succeed) return false
        cancelled += key
        return true
    }

    override fun snooze(key: String): Boolean {
        if (!succeed) return false
        snoozed += key
        return true
    }

    override fun refresh() {
        refreshes++
    }
}

class FakeMediaSessionSource(initial: NowPlayingState? = null) : MediaSessionSource {
    private val _nowPlaying = MutableStateFlow(initial)
    override val nowPlaying: StateFlow<NowPlayingState?> = _nowPlaying.asStateFlow()

    var started = 0
    var stopped = 0
    var refreshes = 0
    var playPauseToggles = 0
    var skipBacks = 0
    var skipForwards = 0
    var opens = 0

    fun emit(state: NowPlayingState?) {
        _nowPlaying.value = state
    }

    override fun start() { started++ }
    override fun stop() { stopped++ }
    override fun refresh() { refreshes++ }
    override fun togglePlayPause() { playPauseToggles++ }
    override fun skipBack() { skipBacks++ }
    override fun skipForward() { skipForwards++ }
    override fun openPlayer() { opens++ }
}
