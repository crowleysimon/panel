package com.crowleysimon.panel.settings

import com.crowleysimon.panel.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsControllerTest {

    private class FakeAudio : AudioOps {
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

    private class FakeSystem : SystemSettingsOps {
        var pct = 50
        var writable = true
        var rotate = true
        var writeResult = true
        var throwOnWrite = false
        override fun brightnessPercent(): Int = pct
        override fun setBrightnessPercent(percent: Int): Boolean {
            if (throwOnWrite) throw SecurityException("grant revoked")
            if (writeResult) pct = percent
            return writeResult
        }
        override fun canWrite(): Boolean = writable
        override fun autoRotate(): Boolean = rotate
        override fun setAutoRotate(enabled: Boolean): Boolean {
            if (throwOnWrite) throw SecurityException("grant revoked")
            if (writeResult) rotate = enabled
            return writeResult
        }
    }

    private class FakeTorch : TorchOps {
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

    private class FakeDnd : DndOps {
        var access = true
        var active = false
        var writeResult = true
        override fun granted(): Boolean = access
        override fun enabled(): Boolean = active
        override fun setEnabled(enabled: Boolean): Boolean {
            if (!access || !writeResult) return false
            active = enabled
            return true
        }
    }

    private class FakeJumps : JumpOps {
        val opened = mutableListOf<JumpTarget>()
        override fun open(target: JumpTarget): Boolean { opened += target; return true }
    }

    private val audio = FakeAudio()
    private val system = FakeSystem()
    private val torch = FakeTorch()
    private val dnd = FakeDnd()
    private val jumps = FakeJumps()
    private val controller = SettingsController(audio, system, torch, dnd, jumps)

    private fun flat(): List<RowState> = controller.sections.value.flatMap { it.rows }

    private fun row(id: String): RowState = flat().first { it.id == id }

    @Test
    fun `sections are display and sound with exactly 9 spec rows`() {
        val sections = controller.sections.value
        assertEquals(
            listOf(R.string.section_display, R.string.section_sound),
            sections.map { it.title },
        )
        assertEquals(
            listOf(
                RowIds.BRIGHTNESS, RowIds.ROTATE, RowIds.FLASHLIGHT,
                RowIds.PROFILE, RowIds.DND,
                RowIds.VOLUME_MEDIA, RowIds.VOLUME_CALL, RowIds.VOLUME_NOTIFICATION, RowIds.VOLUME_ALARM,
            ),
            flat().map { it.id },
        )
    }

    @Test
    fun `initial values come from ops`() {
        assertEquals(50, (row(RowIds.BRIGHTNESS) as SliderRow).value)
        assertEquals(RingerMode.RING.ordinal, (row(RowIds.PROFILE) as ChoiceRow).selectedIndex)
        assertEquals(5, (row(RowIds.VOLUME_MEDIA) as SliderRow).value)
    }

    @Test
    fun `brightness adjusts by 10 percent steps and clamps at bounds`() {
        controller.perform(RowAction.Adjust(RowIds.BRIGHTNESS, 1))
        assertEquals(60, system.pct)
        system.pct = 95
        controller.perform(RowAction.Adjust(RowIds.BRIGHTNESS, 1))
        assertEquals(100, system.pct)
        controller.perform(RowAction.Adjust(RowIds.BRIGHTNESS, -1))
        assertEquals(90, system.pct)
        system.pct = 5
        controller.perform(RowAction.Adjust(RowIds.BRIGHTNESS, -1))
        assertEquals(0, system.pct)
    }

    @Test
    fun `brightness without write permission requests grant and does not write`() {
        system.writable = false
        system.pct = 40
        val effect = controller.perform(RowAction.Adjust(RowIds.BRIGHTNESS, 1))
        assertEquals(SettingsEffect.OpenWriteSettingsGrant, effect)
        assertEquals(40, system.pct)
    }

    @Test
    fun `volume adjusts one step and clamps at max`() {
        controller.perform(RowAction.Adjust(RowIds.VOLUME_MEDIA, 1))
        assertEquals(6, audio.vols[VolumeStream.MEDIA])
        audio.vols[VolumeStream.MEDIA] = 15
        controller.perform(RowAction.Adjust(RowIds.VOLUME_MEDIA, 1))
        assertEquals(15, audio.vols[VolumeStream.MEDIA])
        controller.perform(RowAction.Adjust(RowIds.VOLUME_MEDIA, -1))
        assertEquals(14, audio.vols[VolumeStream.MEDIA])
    }

    @Test
    fun `profile cycles with wrap in both directions`() {
        controller.perform(RowAction.Cycle(RowIds.PROFILE, 1))
        assertEquals(RingerMode.VIBRATE, audio.mode)
        controller.perform(RowAction.Cycle(RowIds.PROFILE, 1))
        assertEquals(RingerMode.SILENT, audio.mode)
        controller.perform(RowAction.Cycle(RowIds.PROFILE, 1))
        assertEquals(RingerMode.RING, audio.mode)
        controller.perform(RowAction.Cycle(RowIds.PROFILE, -1))
        assertEquals(RingerMode.SILENT, audio.mode)
    }

    @Test
    fun `profile cycling into silent without dnd grant requests grant instead of crashing`() {
        dnd.access = false
        val effect = controller.perform(RowAction.Cycle(RowIds.PROFILE, -1))
        assertEquals(SettingsEffect.OpenDndGrant, effect)
        assertEquals(RingerMode.RING, audio.mode)
    }

    @Test
    fun `profile cycling fails soft when setRingerMode throws SecurityException`() {
        val throwingAudio = object : AudioOps by audio {
            override fun setRingerMode(mode: RingerMode) {
                throw SecurityException("Not allowed to change Do Not Disturb state")
            }
        }
        val guarded = SettingsController(throwingAudio, system, torch, dnd, jumps)
        val effect = guarded.perform(RowAction.Cycle(RowIds.PROFILE, -1))
        assertEquals(SettingsEffect.ShowToast(R.string.toast_write_failed), effect)
    }

    @Test
    fun `dnd without grant requests grant and stays off`() {
        dnd.access = false
        val effect = controller.perform(RowAction.Toggle(RowIds.DND))
        assertEquals(SettingsEffect.OpenDndGrant, effect)
        assertTrue(!dnd.active)
    }

    @Test
    fun `dnd with grant toggles on and reflects in sections`() {
        val effect = controller.perform(RowAction.Toggle(RowIds.DND))
        assertEquals(SettingsEffect.None, effect)
        assertTrue((row(RowIds.DND) as ToggleRow).checked)
        controller.perform(RowAction.Toggle(RowIds.DND))
        assertTrue(!(row(RowIds.DND) as ToggleRow).checked)
    }

    @Test
    fun `rotate without write permission requests grant`() {
        system.writable = false
        val effect = controller.perform(RowAction.Toggle(RowIds.ROTATE))
        assertEquals(SettingsEffect.OpenWriteSettingsGrant, effect)
        assertTrue(system.rotate)
    }

    @Test
    fun `rotate with write permission toggles`() {
        controller.perform(RowAction.Toggle(RowIds.ROTATE))
        assertTrue(!system.rotate)
    }

    @Test
    fun `flashlight unavailable shows toast and stays off`() {
        torch.avail = false
        controller.refresh()                       // what the torch callback does in production
        val effect = controller.perform(RowAction.Toggle(RowIds.FLASHLIGHT))
        assertTrue(effect is SettingsEffect.ShowToast)
        assertTrue(!torch.on)
        val rowState = row(RowIds.FLASHLIGHT) as ToggleRow
        assertTrue(!rowState.enabled)
        assertEquals(R.string.reason_torch_unavailable, rowState.disabledReason)
    }

    @Test
    fun `flashlight toggles when available`() {
        controller.perform(RowAction.Toggle(RowIds.FLASHLIGHT))
        assertTrue(torch.on)
        val torchRow = row(RowIds.FLASHLIGHT) as ToggleRow
        assertTrue(torchRow.enabled && torchRow.checked)
    }

    @Test
    fun `activate jump returns open jump effect and delegates`() {
        assertEquals(
            SettingsEffect.OpenJump(JumpTarget.WIFI),
            controller.perform(RowAction.Activate(RowIds.JUMP_WIFI)),
        )
        assertTrue(controller.openJump(JumpTarget.WIFI))
        assertEquals(listOf(JumpTarget.WIFI), jumps.opened)
    }

    @Test
    fun `refresh reflects external changes`() {
        audio.vols[VolumeStream.MEDIA] = 11
        system.pct = 20
        controller.refresh()
        assertEquals(11, (row(RowIds.VOLUME_MEDIA) as SliderRow).value)
        assertEquals(20, (row(RowIds.BRIGHTNESS) as SliderRow).value)
    }

    @Test
    fun `brightness mapping honors floor of 1 and full range`() {
        assertEquals(1, brightnessToSetting(0))
        assertEquals(255, brightnessToSetting(100))
        assertEquals(128, brightnessToSetting(50))
        assertEquals(0, settingToBrightnessPercent(1))
        assertEquals(100, settingToBrightnessPercent(255))
        assertEquals(50, settingToBrightnessPercent(128))
        for (p in 0..100 step 5) {
            val roundTrip = settingToBrightnessPercent(brightnessToSetting(p))
            assertTrue("p=$p roundTrip=$roundTrip", kotlin.math.abs(roundTrip - p) <= 1)
        }
    }

    @Test
    fun `failed brightness write shows a toast instead of pretending`() {
        system.writeResult = false
        system.pct = 40
        val effect = controller.perform(RowAction.Adjust(RowIds.BRIGHTNESS, 1))
        assertTrue(effect is SettingsEffect.ShowToast)
        assertEquals(40, system.pct)
    }

    @Test
    fun `a throwing settings write is caught and toasted, never crashes`() {
        system.throwOnWrite = true
        val effect = controller.perform(RowAction.Toggle(RowIds.ROTATE))
        assertTrue(effect is SettingsEffect.ShowToast)
        val brightnessEffect = controller.perform(RowAction.Adjust(RowIds.BRIGHTNESS, 1))
        assertTrue(brightnessEffect is SettingsEffect.ShowToast)
        system.throwOnWrite = false
    }

    @Test
    fun `failed dnd write shows a toast`() {
        dnd.writeResult = false
        val effect = controller.perform(RowAction.Toggle(RowIds.DND))
        assertTrue(effect is SettingsEffect.ShowToast)
        assertTrue(!dnd.active)
    }
}
