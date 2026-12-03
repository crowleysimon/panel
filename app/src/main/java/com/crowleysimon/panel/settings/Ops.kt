package com.crowleysimon.panel.settings

enum class RingerMode { RING, VIBRATE, SILENT }

enum class VolumeStream { MEDIA, CALL, NOTIFICATION, ALARM }

enum class JumpTarget { WIFI, BLUETOOTH, AIRPLANE, BATTERY_SAVER }

interface AudioOps {
    fun ringerMode(): RingerMode
    fun setRingerMode(mode: RingerMode)
    fun volume(stream: VolumeStream): Int
    fun maxVolume(stream: VolumeStream): Int
    fun setVolume(stream: VolumeStream, value: Int)
}

interface SystemSettingsOps {
    fun brightnessPercent(): Int

    /** Returns false when the write was refused or threw (grant revoked mid-flight). */
    fun setBrightnessPercent(percent: Int): Boolean
    fun canWrite(): Boolean
    fun autoRotate(): Boolean

    /** Returns false when the write was refused or threw (grant revoked mid-flight). */
    fun setAutoRotate(enabled: Boolean): Boolean
}

interface TorchOps {
    fun available(): Boolean
    fun enabled(): Boolean
    fun setEnabled(enabled: Boolean): Boolean
    fun startObserving(onChanged: (Boolean) -> Unit)
    fun stopObserving()
}

interface DndOps {
    fun granted(): Boolean
    fun enabled(): Boolean

    /** Returns false when the filter could not be set (e.g. grant revoked mid-flight). */
    fun setEnabled(enabled: Boolean): Boolean
}

interface JumpOps {
    fun open(target: JumpTarget): Boolean
}

sealed interface SettingsEffect {
    data object None : SettingsEffect
    data object OpenDndGrant : SettingsEffect
    data object OpenWriteSettingsGrant : SettingsEffect
    data class OpenJump(val target: JumpTarget) : SettingsEffect
    data class ShowToast(val message: Int) : SettingsEffect
}

object RowIds {
    const val PROFILE = "profile"
    const val DND = "dnd"
    const val BRIGHTNESS = "brightness"
    const val VOLUME_MEDIA = "volume_media"
    const val VOLUME_CALL = "volume_call"
    const val VOLUME_NOTIFICATION = "volume_notification"
    const val VOLUME_ALARM = "volume_alarm"
    const val FLASHLIGHT = "flashlight"
    const val ROTATE = "rotate"
    const val JUMP_WIFI = "jump_wifi"
    const val JUMP_BLUETOOTH = "jump_bluetooth"
    const val JUMP_AIRPLANE = "jump_airplane"
    const val JUMP_BATTERY = "jump_battery"
    const val THEME = "theme"
    const val HINT_STYLE = "hint_bar_style"
    const val PANEL_SETUP = "panel_setup"
}
