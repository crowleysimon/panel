package com.crowleysimon.panel.settings

import android.hardware.camera2.CameraManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FlashCapableCameraSelectionTest {
    private class Manager(vararg cameras: Pair<String, TorchCameraInfo>) : TorchCameraManager {
        var ids = cameras.map { it.first }
        val capabilities = cameras.toMap().toMutableMap()
        lateinit var callback: CameraManager.TorchCallback
        val activations = mutableListOf<Pair<String, Boolean>>()
        var infoReads = 0
        override fun cameraIds() = ids
        override fun info(id: String) = capabilities[id]!!.also { infoReads++ }
        override fun setTorchMode(id: String, enabled: Boolean) {
            activations += id to enabled
            callback.onTorchModeChanged(id, enabled)
        }
        override fun register(callback: CameraManager.TorchCallback) { this.callback = callback }
        override fun unregister(callback: CameraManager.TorchCallback) {}
    }

    @Test
    fun `front without flash cannot mask rear flash on secondary camera`() {
        val manager = Manager(
            "front" to TorchCameraInfo(hasFlash = false, backFacing = false),
            "rear-secondary" to TorchCameraInfo(hasFlash = true, backFacing = true),
        )
        val torch = AndroidTorchOps(manager)
        torch.startObserving {}
        manager.callback.onTorchModeChanged("front", false)
        manager.callback.onTorchModeChanged("rear-secondary", false)
        assertTrue(torch.available())
        assertTrue(torch.setEnabled(true))
        assertEquals(listOf("rear-secondary" to true), manager.activations)
        assertTrue(torch.enabled())
        torch.stopObserving()
    }

    @Test
    fun `back flash is preferred and unchanged camera list is not re-queried`() {
        val manager = Manager(
            "front-flash" to TorchCameraInfo(hasFlash = true, backFacing = false),
            "rear-flash" to TorchCameraInfo(hasFlash = true, backFacing = true),
        )
        val torch = AndroidTorchOps(manager)
        torch.startObserving {}
        manager.callback.onTorchModeChanged("rear-flash", false)
        manager.callback.onTorchModeChanged("front-flash", false)
        val reads = manager.infoReads
        assertTrue(torch.setEnabled(true))
        assertEquals("rear-flash", manager.activations.single().first)
        assertEquals(reads, manager.infoReads)
        torch.stopObserving()
    }

    @Test
    fun `unavailable rear falls back to ready front and changed list reselects`() {
        val manager = Manager(
            "0" to TorchCameraInfo(hasFlash = false, backFacing = false),
            "rear" to TorchCameraInfo(hasFlash = true, backFacing = true),
            "front" to TorchCameraInfo(hasFlash = true, backFacing = false),
        )
        val torch = AndroidTorchOps(manager)
        torch.startObserving {}
        listOf("rear", "front", "0").forEach { manager.callback.onTorchModeChanged(it, false) }
        manager.callback.onTorchModeUnavailable("rear")
        assertTrue(torch.setEnabled(true))
        assertEquals("front", manager.activations.single().first)

        torch.setEnabled(false)
        manager.callback.onTorchModeUnavailable("front")
        manager.ids = listOf("rear", "front")
        manager.callback.onTorchModeChanged("rear", false)
        assertTrue(torch.available())
        assertTrue(torch.setEnabled(true))
        assertEquals("rear", manager.activations.last().first)
        torch.stopObserving()
    }

    @Test
    fun `no flash capable camera cannot be activated`() {
        val manager = Manager("front" to TorchCameraInfo(hasFlash = false, backFacing = false))
        val torch = AndroidTorchOps(manager)
        torch.startObserving {}
        manager.callback.onTorchModeChanged("front", false)
        assertFalse(torch.available())
        assertFalse(torch.setEnabled(true))
        assertTrue(manager.activations.isEmpty())
        torch.stopObserving()
    }
}
