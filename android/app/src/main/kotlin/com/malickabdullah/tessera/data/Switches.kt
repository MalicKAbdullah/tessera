package com.malickabdullah.tessera.data

import android.bluetooth.BluetoothManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.wifi.WifiManager

enum class Ringer(val label: String) { RING("Off"), VIBRATE("Vibrate"), SILENT("On") }

/** [bluetooth] and [torch] are null on a phone without the hardware. */
data class SwitchState(val wifi: Boolean, val bluetooth: Boolean?, val torch: Boolean?, val ringer: Ringer)

/** All readable without a permission the user has to grant. */
object SwitchSource {
    fun read(context: Context): SwitchState {
        val audio = context.getSystemService(AudioManager::class.java)
        return SwitchState(
            wifi = context.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled,
            bluetooth = context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled,
            torch = torchOn(context),
            ringer = when (audio.ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> Ringer.SILENT
                AudioManager.RINGER_MODE_VIBRATE -> Ringer.VIBRATE
                else -> Ringer.RING
            },
        )
    }

    /** The first camera with a flash. */
    fun torchCamera(context: Context): String? {
        val manager = context.getSystemService(CameraManager::class.java)
        return manager.cameraIdList.firstOrNull { manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
    }

    private fun torchOn(context: Context): Boolean? {
        val camera = torchCamera(context) ?: return null
        val manager = context.getSystemService(CameraManager::class.java)
        var on = false
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == camera) on = enabled
            }
        }
        // Registering reports every torch's present mode at once, on the executor given.
        manager.registerTorchCallback({ it.run() }, callback)
        manager.unregisterTorchCallback(callback)
        return on
    }
}
