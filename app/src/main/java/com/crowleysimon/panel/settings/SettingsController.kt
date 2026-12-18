package com.crowleysimon.panel.settings

import com.crowleysimon.panel.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Maps slider percentages onto the 1..255 brightness range with a floor of 1. */
fun brightnessToSetting(percent: Int): Int =
    1 + ((254 * percent.coerceIn(0, 100) + 50) / 100)

fun settingToBrightnessPercent(setting: Int): Int =
    (((setting - 1).coerceIn(0, 254) * 100) + 127) / 254

@Singleton
class SettingsController @Inject constructor(
    private val audio: AudioOps,
    private val systemSettings: SystemSettingsOps,
    private val torch: TorchOps,
    private val dnd: DndOps,
    private val jumps: JumpOps,
) {
    private val _sections = MutableStateFlow(buildSections())
    val sections: StateFlow<List<SettingsSection>> = _sections.asStateFlow()

    fun refresh() {
        _sections.value = buildSections()
    }

    fun onStart() {
        torch.startObserving { refresh() }
        refresh()
    }

    fun onStop() {
        torch.stopObserving()
    }

    fun perform(action: RowAction): SettingsEffect = when (action) {
        is RowAction.Toggle -> toggle(action.id)
        is RowAction.Adjust -> adjust(action.id, action.delta)
        is RowAction.Cycle -> cycle(action.id, action.delta)
        is RowAction.Activate -> activate(action.id)
    }

    fun openJump(target: JumpTarget): Boolean = jumps.open(target)

    private fun toggle(id: String): SettingsEffect = when (id) {
        RowIds.DND -> {
            if (!dnd.granted()) {
                SettingsEffect.OpenDndGrant
            } else {
                writeSetting { dnd.setEnabled(!dnd.enabled()) }
            }
        }

        RowIds.FLASHLIGHT -> {
            if (!torch.available() || !torch.setEnabled(!torch.enabled())) {
                SettingsEffect.ShowToast(R.string.reason_torch_unavailable)
            } else {
                refresh()
                SettingsEffect.None
            }
        }

        RowIds.ROTATE -> {
            if (!systemSettings.canWrite()) {
                SettingsEffect.OpenWriteSettingsGrant
            } else {
                writeSetting { systemSettings.setAutoRotate(!systemSettings.autoRotate()) }
            }
        }

        else -> SettingsEffect.None
    }

    /**
     * Runs a settings write, refreshes the rows either way, and converts any
     * failure (false return or thrown SecurityException) into a toast effect —
     * spec §8: every settings write path fails soft, never crashes.
     */
    private fun writeSetting(block: () -> Boolean): SettingsEffect {
        val ok = try {
            block()
        } catch (_: Exception) {
            false
        }
        refresh()
        return if (ok) SettingsEffect.None else SettingsEffect.ShowToast(R.string.toast_write_failed)
    }

    private fun adjust(id: String, delta: Int): SettingsEffect = when (id) {
        RowIds.BRIGHTNESS -> {
            if (!systemSettings.canWrite()) {
                SettingsEffect.OpenWriteSettingsGrant
            } else {
                val current = systemSettings.brightnessPercent()
                val target = (current + delta * BRIGHTNESS_STEP_PERCENT).coerceIn(0, 100)
                if (target == current) {
                    refresh()
                    SettingsEffect.None
                } else {
                    writeSetting { systemSettings.setBrightnessPercent(target) }
                }
            }
        }

        RowIds.VOLUME_MEDIA, RowIds.VOLUME_CALL, RowIds.VOLUME_NOTIFICATION, RowIds.VOLUME_ALARM -> {
            val stream = streamFor(id)
            val current = audio.volume(stream)
            val target = (current + delta).coerceIn(0, audio.maxVolume(stream))
            if (target == current) {
                refresh()
                SettingsEffect.None
            } else {
                writeSetting {
                    audio.setVolume(stream, target)
                    true
                }
            }
        }

        else -> SettingsEffect.None
    }

    private fun cycle(id: String, delta: Int): SettingsEffect {
        if (id != RowIds.PROFILE) return SettingsEffect.None
        val modes = RingerMode.entries
        val current = audio.ringerMode()
        val next = modes[(modes.indexOf(current) + delta).mod(modes.size)]
        if ((next == RingerMode.SILENT || current == RingerMode.SILENT) && !dnd.granted()) {
            return SettingsEffect.OpenDndGrant
        }
        return writeSetting {
            audio.setRingerMode(next)
            true
        }
    }

    private fun activate(id: String): SettingsEffect = when (id) {
        RowIds.JUMP_WIFI -> SettingsEffect.OpenJump(JumpTarget.WIFI)
        RowIds.JUMP_BLUETOOTH -> SettingsEffect.OpenJump(JumpTarget.BLUETOOTH)
        RowIds.JUMP_AIRPLANE -> SettingsEffect.OpenJump(JumpTarget.AIRPLANE)
        RowIds.JUMP_BATTERY -> SettingsEffect.OpenJump(JumpTarget.BATTERY_SAVER)
        else -> toggle(id)
    }

    private fun streamFor(id: String): VolumeStream = when (id) {
        RowIds.VOLUME_MEDIA -> VolumeStream.MEDIA
        RowIds.VOLUME_CALL -> VolumeStream.CALL
        RowIds.VOLUME_NOTIFICATION -> VolumeStream.NOTIFICATION
        else -> VolumeStream.ALARM
    }

    private fun buildSections(): List<SettingsSection> {
        val canWrite = systemSettings.canWrite()
        val torchAvailable = torch.available()
        val dndGranted = dnd.granted()
        val brightness = systemSettings.brightnessPercent()

        val display = SettingsSection(
            title = R.string.section_display,
            rows = listOf(
                SliderRow(
                    id = RowIds.BRIGHTNESS,
                    label = R.string.row_brightness,
                    value = brightness,
                    max = 100,
                    enabled = canWrite,
                    disabledReason = if (canWrite) null else R.string.reason_needs_write_settings,
                ),
                ToggleRow(
                    id = RowIds.ROTATE,
                    label = R.string.row_auto_rotate,
                    checked = systemSettings.autoRotate(),
                    enabled = canWrite,
                    disabledReason = if (canWrite) null else R.string.reason_needs_write_settings,
                ),
                ToggleRow(
                    id = RowIds.FLASHLIGHT,
                    label = R.string.row_flashlight,
                    checked = torch.enabled(),
                    enabled = torchAvailable,
                    disabledReason = if (torchAvailable) null else R.string.reason_torch_unavailable,
                ),
            ),
        )

        val sound = SettingsSection(
            title = R.string.section_sound,
            rows = listOf(
                ChoiceRow(
                    id = RowIds.PROFILE,
                    label = R.string.row_profile,
                    options = listOf(R.string.row_profile_ring, R.string.row_profile_vibrate, R.string.row_profile_silent),
                    selectedIndex = audio.ringerMode().ordinal,
                ),
                ToggleRow(
                    id = RowIds.DND,
                    label = R.string.row_dnd,
                    checked = dnd.enabled(),
                    enabled = dndGranted,
                    disabledReason = if (dndGranted) null else R.string.reason_needs_dnd_access,
                ),
                volumeRow(RowIds.VOLUME_MEDIA, R.string.row_volume_media),
                volumeRow(RowIds.VOLUME_CALL, R.string.row_volume_call),
                volumeRow(RowIds.VOLUME_NOTIFICATION, R.string.row_volume_notification),
                volumeRow(RowIds.VOLUME_ALARM, R.string.row_volume_alarm),
            ),
        )

        // Spec §4: the root body is EXACTLY these 9 numbered rows; the four jumps
        // live on the pushed Settings screen only (family cap rule: never > 9).
        return listOf(display, sound)
    }

    private fun volumeRow(id: String, label: Int): SliderRow {
        val stream = streamFor(id)
        val value = audio.volume(stream)
        return SliderRow(id, label, value, audio.maxVolume(stream))
    }

    companion object {
        const val BRIGHTNESS_STEP_PERCENT = 10
    }
}
