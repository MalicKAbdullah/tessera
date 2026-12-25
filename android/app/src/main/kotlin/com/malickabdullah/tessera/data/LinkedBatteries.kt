package com.malickabdullah.tessera.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.view.InputDevice
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Engine
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.security.Vault
import org.json.JSONObject
import java.util.UUID

enum class DeviceKind { EARBUDS, WATCH, KEYBOARD, PEN, GAMEPAD, MOUSE, OTHER }

/** A connected accessory and its battery, 0 to 100. */
data class LinkedBattery(val name: String, val kind: DeviceKind, val level: Int)

/**
 * Batteries of accessories, from the two places Android lets an app look:
 * input devices (keyboards, pens, controllers; Android 12 on, no permission),
 * and Bluetooth LE devices that offer the standard Battery Service, which
 * need the nearby devices permission. Android gives apps no level for other
 * earbuds or watches.
 */
@SuppressLint("MissingPermission")
object LinkedBatteries {
    private const val DOC = "links"
    private const val MAX_AGE_MS = 10 * 60_000L
    private val SERVICE = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    private val LEVEL = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

    fun read(context: Context): List<LinkedBattery> {
        val json = cache(context)
        val bluetooth = connected(context).mapNotNull { device ->
            val entry = json.optJSONObject(device.address) ?: return@mapNotNull null
            if (entry.isNull("level")) return@mapNotNull null
            LinkedBattery(entry.getString("name"), DeviceKind.valueOf(entry.getString("kind")), entry.getInt("level"))
        }
        return (inputs() + bluetooth).distinctBy { it.name }
    }

    /** Asks each connected LE device whose answer has aged; a changed level redraws the widgets. */
    fun refresh(context: Context, nowMs: Long) {
        val app = context.applicationContext
        connected(app).forEach { device ->
            val entry = cache(app).optJSONObject(device.address)
            if (entry != null && nowMs - entry.getLong("at") < MAX_AGE_MS) return@forEach
            // Marked before asking, so the redraws that follow do not ask again.
            put(app, device.address, (entry ?: JSONObject().put("level", JSONObject.NULL)).put("at", nowMs))
            device.connectGatt(app, false, Reader(app))
        }
    }

    private class Reader(private val context: Context) : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) gatt.discoverServices() else gatt.close()
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val characteristic = gatt.getService(SERVICE)?.getCharacteristic(LEVEL)
            if (characteristic == null || !gatt.readCharacteristic(characteristic)) gatt.close()
        }

        @Deprecated("The only form before Android 13")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) received(gatt, characteristic.value, status)
        }

        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray, status: Int) =
            received(gatt, value, status)

        private fun received(gatt: BluetoothGatt, value: ByteArray, status: Int) {
            val level = value.firstOrNull()?.toInt()?.takeIf { status == BluetoothGatt.GATT_SUCCESS && it in 0..100 }
            if (level != null) {
                val device = gatt.device
                val entry = cache(context).getJSONObject(device.address)
                val changed = entry.isNull("level") || entry.getInt("level") != level
                put(context, device.address, entry.put("level", level).put("name", device.name ?: device.address).put("kind", kind(device).name))
                if (changed) Engine.refresh(context, Signal.LINKS)
            }
            gatt.disconnect()
            gatt.close()
        }
    }

    private fun connected(context: Context): List<BluetoothDevice> {
        if (!Access.BLUETOOTH.granted(context)) return emptyList()
        val manager = context.getSystemService(BluetoothManager::class.java) ?: return emptyList()
        return manager.getConnectedDevices(BluetoothProfile.GATT)
    }

    private fun kind(device: BluetoothDevice): DeviceKind {
        val type = device.bluetoothClass?.deviceClass
        return when {
            type == BluetoothClass.Device.WEARABLE_WRIST_WATCH -> DeviceKind.WATCH
            device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO -> DeviceKind.EARBUDS
            device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.PERIPHERAL -> DeviceKind.KEYBOARD
            else -> DeviceKind.OTHER
        }
    }

    private fun inputs(): List<LinkedBattery> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyList()
        return InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }.mapNotNull { device ->
            val battery = device.batteryState
            if (device.isVirtual || !battery.isPresent || battery.capacity.isNaN()) return@mapNotNull null
            val kind = when {
                device.supportsSource(InputDevice.SOURCE_STYLUS) -> DeviceKind.PEN
                device.supportsSource(InputDevice.SOURCE_GAMEPAD) -> DeviceKind.GAMEPAD
                device.supportsSource(InputDevice.SOURCE_MOUSE) -> DeviceKind.MOUSE
                else -> DeviceKind.KEYBOARD
            }
            LinkedBattery(device.name, kind, (battery.capacity * 100).toInt())
        }
    }

    private fun cache(context: Context) = Vault.readText(context, DOC)?.let(::JSONObject) ?: JSONObject()

    @Synchronized
    private fun put(context: Context, address: String, entry: JSONObject) =
        Vault.writeText(context, DOC, cache(context).put(address, entry).toString())
}
