package com.blacklauncher.app.services

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hardware Flashlight controller using CameraManager.setTorchMode (Android 6.0+).
 * Requires ZERO android.permission.CAMERA and degrades gracefully on emulators/Waydroid.
 */
object TorchController {

    private val _isTorchOn = MutableStateFlow(false)
    val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()

    @Volatile
    private var registered = false

    @Volatile
    private var flashCameraId: String? = null

    fun init(context: Context) {
        if (registered) return
        val cm = context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        flashCameraId = findFlashCameraId(cm)
        if (flashCameraId == null) return
        runCatching {
            cm.registerTorchCallback(
                object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        if (cameraId == flashCameraId) {
                            _isTorchOn.value = enabled
                        }
                    }

                    override fun onTorchModeUnavailable(cameraId: String) {
                        if (cameraId == flashCameraId) {
                            _isTorchOn.value = false
                        }
                    }
                },
                Handler(Looper.getMainLooper())
            )
            registered = true
        }
    }

    fun toggle(context: Context): Boolean {
        val cm = context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        val id = flashCameraId ?: cm?.let { findFlashCameraId(it) }.also { flashCameraId = it }
        if (cm == null || id == null) {
            Toast.makeText(context, "Вспышка недоступна на этом устройстве", Toast.LENGTH_SHORT).show()
            return false
        }
        val next = !_isTorchOn.value
        val ok = runCatching {
            cm.setTorchMode(id, next)
            _isTorchOn.value = next
            true
        }.getOrElse {
            Toast.makeText(context, "Не удалось переключить фонарик", Toast.LENGTH_SHORT).show()
            false
        }
        return ok
    }

    private fun findFlashCameraId(cm: CameraManager): String? = runCatching {
        cm.cameraIdList.firstOrNull { id ->
            val chars = cm.getCameraCharacteristics(id)
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            hasFlash && isBack
        } ?: cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()
}
