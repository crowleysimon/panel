package com.crowleysimon.panel.settings

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class AndroidAudioOps @Inject constructor(@ApplicationContext context: Context) : AudioOps {
    private val audio = context.getSystemService(AudioManager::class.java)

    private fun streamOf(stream: VolumeStream): Int = when (stream) {
        VolumeStream.MEDIA -> AudioManager.STREAM_MUSIC
        VolumeStream.CALL -> AudioManager.STREAM_VOICE_CALL
        VolumeStream.NOTIFICATION -> AudioManager.STREAM_NOTIFICATION
        VolumeStream.ALARM -> AudioManager.STREAM_ALARM
    }

    override fun ringerMode(): RingerMode = when (audio.ringerMode) {
        AudioManager.RINGER_MODE_VIBRATE -> RingerMode.VIBRATE
        AudioManager.RINGER_MODE_SILENT -> RingerMode.SILENT
        else -> RingerMode.RING
    }

    override fun setRingerMode(mode: RingerMode) {
        val internal = when (mode) {
            RingerMode.RING -> AudioManager.RINGER_MODE_NORMAL
            RingerMode.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
            RingerMode.SILENT -> AudioManager.RINGER_MODE_SILENT
        }
        audio.setRingerMode(internal)
    }

    override fun volume(stream: VolumeStream): Int = audio.getStreamVolume(streamOf(stream))

    override fun maxVolume(stream: VolumeStream): Int = audio.getStreamMaxVolume(streamOf(stream))

    override fun setVolume(stream: VolumeStream, value: Int) {
        audio.setStreamVolume(streamOf(stream), value, 0)
    }
}

class AndroidSystemSettingsOps @Inject constructor(@ApplicationContext private val context: Context) : SystemSettingsOps {

    private fun rawBrightness(): Int =
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)

    override fun brightnessPercent(): Int = settingToBrightnessPercent(rawBrightness())

    override fun setBrightnessPercent(percent: Int): Boolean {
        val target = brightnessToSetting(percent)
        if (target == rawBrightness()) return true       // skip redundant writes (spec §8)
        return try {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, target)
        } catch (e: SecurityException) {
            false                        // grant revoked mid-session; controller toasts
        }
    }

    override fun canWrite(): Boolean = Settings.System.canWrite(context)

    override fun autoRotate(): Boolean =
        Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1

    override fun setAutoRotate(enabled: Boolean): Boolean {
        return try {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (enabled) 1 else 0,
            )
        } catch (e: SecurityException) {
            false                        // same fail-soft rule as brightness
        }
    }
}

class AndroidTorchOps @Inject constructor(@ApplicationContext context: Context) : TorchOps {
    private val cameraManager = context.getSystemService(CameraManager::class.java)

    @Volatile private var available = false
    @Volatile private var on = false
    @Volatile private var preferredId: String? = null
    private val unavailableIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private var callback: CameraManager.TorchCallback? = null

    override fun available(): Boolean = available

    override fun enabled(): Boolean = on

    override fun setEnabled(enabled: Boolean): Boolean = try {
        val cameraId = cameraManager.cameraIdList.firstOrNull() ?: return false
        cameraManager.setTorchMode(cameraId, enabled)
        on = enabled
        true
    } catch (e: Exception) {
        false                                   // no camera, or torch held elsewhere
    }

    override fun startObserving(onChanged: (Boolean) -> Unit) {
        if (callback != null) return
        // Fail-soft (spec §8): some shadows and GSI vendors have no camera service —
        // degrade to "flashlight unavailable" instead of crashing onStart. The null
        // callback lets the next onStart retry registration.
        try {
            preferredId = cameraManager.cameraIdList.firstOrNull()
            val cb = object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    unavailableIds.remove(cameraId)
                    available = preferredId != null && preferredId !in unavailableIds
                    if (cameraId == preferredId) on = enabled
                    onChanged(available)
                }

                override fun onTorchModeUnavailable(cameraId: String) {
                    unavailableIds.add(cameraId)
                    available = false
                    onChanged(false)
                }
            }
            callback = cb
            cameraManager.registerTorchCallback(cb, null)
        } catch (e: Exception) {
            preferredId = null
            available = false
        }
    }

    override fun stopObserving() {
        callback?.let(cameraManager::unregisterTorchCallback)
        callback = null
    }
}

class AndroidDndOps @Inject constructor(@ApplicationContext context: Context) : DndOps {
    private val notificationManager = context.getSystemService(NotificationManager::class.java)

    override fun granted(): Boolean = notificationManager.isNotificationPolicyAccessGranted

    override fun enabled(): Boolean =
        notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL

    override fun setEnabled(enabled: Boolean): Boolean {
        if (!granted()) return false
        return try {
            notificationManager.setInterruptionFilter(
                if (enabled) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL,
            )
            true
        } catch (e: SecurityException) {
            false
        }
    }
}

class AndroidJumpOps @Inject constructor(@ApplicationContext private val context: Context) : JumpOps {
    override fun open(target: JumpTarget): Boolean {
        val action = when (target) {
            JumpTarget.WIFI -> Settings.ACTION_WIFI_SETTINGS
            JumpTarget.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            JumpTarget.AIRPLANE -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            JumpTarget.BATTERY_SAVER -> Settings.ACTION_BATTERY_SAVER_SETTINGS
        }
        return try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}
