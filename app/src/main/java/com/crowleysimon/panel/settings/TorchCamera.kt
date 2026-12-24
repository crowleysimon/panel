package com.crowleysimon.panel.settings

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

internal data class TorchCameraInfo(val hasFlash: Boolean, val backFacing: Boolean)

/** Small hardware seam; real [CameraManager] behavior stays at the adapter edge. */
internal interface TorchCameraManager {
    fun cameraIds(): List<String>
    fun info(id: String): TorchCameraInfo
    fun setTorchMode(id: String, enabled: Boolean)
    fun register(callback: CameraManager.TorchCallback)
    fun unregister(callback: CameraManager.TorchCallback)
}

private class SystemTorchCameraManager(context: Context) : TorchCameraManager {
    private val manager = context.getSystemService(CameraManager::class.java)

    override fun cameraIds(): List<String> = manager.cameraIdList.toList()

    override fun info(id: String): TorchCameraInfo {
        val characteristics = manager.getCameraCharacteristics(id)
        return TorchCameraInfo(
            hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true,
            backFacing = characteristics.get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK,
        )
    }

    override fun setTorchMode(id: String, enabled: Boolean) = manager.setTorchMode(id, enabled)

    override fun register(callback: CameraManager.TorchCallback) =
        manager.registerTorchCallback(callback, null)

    override fun unregister(callback: CameraManager.TorchCallback) =
        manager.unregisterTorchCallback(callback)
}

class AndroidTorchOps internal constructor(
    private val manager: TorchCameraManager,
) : TorchOps {
    @Inject
    constructor(@ApplicationContext context: Context) : this(SystemTorchCameraManager(context))

    @Volatile private var available = false
    @Volatile private var on = false
    private val readyIds = mutableSetOf<String>()
    private val unavailableIds = mutableSetOf<String>()
    private val onIds = mutableSetOf<String>()
    private var selectedId: String? = null
    private var observedIds: List<String> = emptyList()
    private var capabilities: Map<String, TorchCameraInfo> = emptyMap()
    private var callback: CameraManager.TorchCallback? = null

    override fun available(): Boolean = available
    override fun enabled(): Boolean = on

    override fun setEnabled(enabled: Boolean): Boolean = synchronized(this) {
        val id = chooseCamera(preferReady = true) ?: return@synchronized false
        try {
            manager.setTorchMode(id, enabled)
            if (enabled) onIds += id else onIds -= id
            publishState()
            true
        } catch (e: Exception) {
            false // No flash, missing camera, or the torch held elsewhere.
        }
    }

    override fun startObserving(onChanged: (Boolean) -> Unit) {
        synchronized(this) {
            if (callback != null) return
            try {
                val cb = object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        synchronized(this@AndroidTorchOps) {
                            readyIds += cameraId
                            unavailableIds -= cameraId
                            if (enabled) onIds += cameraId else onIds -= cameraId
                            refresh()
                            onChanged(available)
                        }
                    }

                    override fun onTorchModeUnavailable(cameraId: String) {
                        synchronized(this@AndroidTorchOps) {
                            unavailableIds += cameraId
                            readyIds -= cameraId
                            onIds -= cameraId
                            refresh()
                            onChanged(available)
                        }
                    }
                }
                chooseCamera(preferReady = false)
                callback = cb
                manager.register(cb)
            } catch (e: Exception) {
                clearSelection()
            }
        }
    }

    override fun stopObserving() {
        synchronized(this) {
            callback?.let { cb -> runCatching { manager.unregister(cb) } }
            callback = null
            clearSelection()
        }
    }

    private fun refresh() {
        chooseCamera(preferReady = true)
        publishState()
    }

    /** Choose capability, preferring a ready rear camera; only callbacks change availability. */
    private fun chooseCamera(preferReady: Boolean): String? {
        val ids = try { manager.cameraIds() } catch (e: Exception) {
            clearSelection()
            return null
        }
        if (ids != observedIds) {
            observedIds = ids
            selectedId = null
            capabilities = ids.mapNotNull { id ->
                try { id to manager.info(id) } catch (e: Exception) { null }
            }.toMap()
        }
        val eligible = ids.filter { capabilities[it]?.hasFlash == true }
        fun isReady(id: String) = id in readyIds && id !in unavailableIds
        fun isBack(id: String) = capabilities[id]?.backFacing == true
        fun rank(id: String) = when {
            isBack(id) && isReady(id) -> 0
            isReady(id) -> 1
            isBack(id) -> 2
            else -> 3
        }

        selectedId = when {
            preferReady && selectedId != null && selectedId in eligible && isReady(selectedId!!) ->
                selectedId
            preferReady -> eligible.minByOrNull(::rank)?.takeIf(::isReady)
            selectedId in eligible -> selectedId
            else -> eligible.minByOrNull { if (isBack(it)) 0 else 1 }
        }
        publishState()
        return selectedId
    }

    private fun clearSelection() {
        observedIds = emptyList()
        capabilities = emptyMap()
        selectedId = null
        readyIds.clear()
        unavailableIds.clear()
        onIds.clear()
        publishState()
    }

    /** UI state describes exactly the selected ID, not unrelated camera callbacks. */
    private fun publishState() {
        val id = selectedId
        available = id != null && id in readyIds && id !in unavailableIds
        on = available && id in onIds
    }
}
