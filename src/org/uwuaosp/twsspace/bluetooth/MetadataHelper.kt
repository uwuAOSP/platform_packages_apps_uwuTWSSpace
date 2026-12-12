/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.bluetooth

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.util.Log
import org.uwuaosp.twsspace.model.DeviceForm
import org.uwuaosp.twsspace.model.BatteryReading
import org.uwuaosp.twsspace.model.BatteryState
import org.uwuaosp.twsspace.model.TwsDeviceState
import java.util.concurrent.ConcurrentHashMap

/**
 * Safely updates [BluetoothDevice] metadata so AOSP Settings'
 * `DeviceSettingServiceConnection` and `AdvancedBluetoothDetailsHeaderController`
 * discover uwuTWSSpace and display live battery levels.
 */
internal object MetadataHelper {
    private const val TAG = "TwsMetadataHelper"
    private const val METADATA_FAST_PAIR_CUSTOMIZED_FIELDS = 25
    private const val KEY_PACKAGE = "DEVICE_SETTINGS_CONFIG_PACKAGE_NAME"
    private const val KEY_CLASS = "DEVICE_SETTINGS_CONFIG_CLASS"
    private const val KEY_ACTION = "DEVICE_SETTINGS_CONFIG_ACTION"

    private const val PACKAGE_NAME = "org.uwuaosp.twsspace"
    private const val CONFIG_CLASS_NAME = "org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService"
    private const val CONFIG_ACTION = "org.uwuaosp.twsspace.action.DEVICE_SETTINGS_CONFIG"
    private val publishedBattery = ConcurrentHashMap<String, BatteryState>()

    fun registerSettingsProvider(device: BluetoothDevice) {
        try {
            val existing = device.getMetadata(METADATA_FAST_PAIR_CUSTOMIZED_FIELDS)
                ?.toString(Charsets.UTF_8)
                .orEmpty()
            var updated = upsertTag(existing, KEY_PACKAGE, PACKAGE_NAME)
            updated = upsertTag(updated, KEY_CLASS, CONFIG_CLASS_NAME)
            updated = upsertTag(updated, KEY_ACTION, CONFIG_ACTION)
            if (updated != existing) {
                device.setMetadata(
                    METADATA_FAST_PAIR_CUSTOMIZED_FIELDS,
                    updated.toByteArray(Charsets.UTF_8),
                )
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing BLUETOOTH_PRIVILEGED for metadata registration", e)
        }
    }

    fun unregisterSettingsProvider(device: BluetoothDevice) {
        try {
            val existing = device.getMetadata(METADATA_FAST_PAIR_CUSTOMIZED_FIELDS)
                ?.toString(Charsets.UTF_8) ?: return
            if (!existing.contains("<$KEY_PACKAGE>$PACKAGE_NAME</$KEY_PACKAGE>")) return
            val updated = listOf(KEY_PACKAGE, KEY_CLASS, KEY_ACTION).fold(existing) { text, tag ->
                text.replace(Regex("<$tag>.*?</$tag>"), "")
            }
            device.setMetadata(METADATA_FAST_PAIR_CUSTOMIZED_FIELDS, updated.toByteArray(Charsets.UTF_8))
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing BLUETOOTH_PRIVILEGED for metadata removal", e)
        }
    }

    fun updateDeviceMetadata(context: Context, device: BluetoothDevice, state: TwsDeviceState) {
        try {
            if (device.getMetadata(BluetoothDevice.METADATA_MANUFACTURER_NAME) == null) {
                device.setMetadata(
                    BluetoothDevice.METADATA_MANUFACTURER_NAME,
                    state.brand.toByteArray(Charsets.UTF_8),
                )
            }
            if (device.getMetadata(BluetoothDevice.METADATA_MODEL_NAME) == null) {
                val name = context.getString(state.marketingNameRes)
                device.setMetadata(
                    BluetoothDevice.METADATA_MODEL_NAME,
                    name.toByteArray(Charsets.UTF_8),
                )
            }

            if (state.form == DeviceForm.EARBUDS) {
                if (device.getMetadata(BluetoothDevice.METADATA_IS_UNTETHERED_HEADSET) == null) {
                    device.setMetadata(
                        BluetoothDevice.METADATA_IS_UNTETHERED_HEADSET,
                        "true".toByteArray(Charsets.UTF_8),
                    )
                }
                if (device.getMetadata(BluetoothDevice.METADATA_DEVICE_TYPE) == null) {
                    device.setMetadata(
                        BluetoothDevice.METADATA_DEVICE_TYPE,
                        BluetoothDevice.DEVICE_TYPE_UNTETHERED_HEADSET.toByteArray(Charsets.UTF_8),
                    )
                }
            } else if (device.getMetadata(BluetoothDevice.METADATA_DEVICE_TYPE) == null) {
                device.setMetadata(
                    BluetoothDevice.METADATA_DEVICE_TYPE,
                    BluetoothDevice.DEVICE_TYPE_DEFAULT.toByteArray(Charsets.UTF_8),
                )
            }

            val bat = state.battery
            val previous = publishedBattery.put(device.address, bat)
            publishReading(device, bat.left, previous?.left,
                BluetoothDevice.METADATA_UNTETHERED_LEFT_BATTERY, BluetoothDevice.METADATA_UNTETHERED_LEFT_CHARGING)
            publishReading(device, bat.right, previous?.right,
                BluetoothDevice.METADATA_UNTETHERED_RIGHT_BATTERY, BluetoothDevice.METADATA_UNTETHERED_RIGHT_CHARGING)
            publishReading(device, bat.case, previous?.case,
                BluetoothDevice.METADATA_UNTETHERED_CASE_BATTERY, BluetoothDevice.METADATA_UNTETHERED_CASE_CHARGING)

            val mainLevel = bat.main?.level ?: listOfNotNull(bat.left?.level, bat.right?.level).minOrNull()
            val mainCharging = bat.main?.isCharging ?: if (
                bat.left?.isCharging != null && bat.right?.isCharging != null
            ) bat.left.isCharging == true && bat.right.isCharging == true else null
            val previousMain = previous?.main ?: listOfNotNull(previous?.left, previous?.right).minByOrNull { it.level }
            publishReading(device, mainLevel?.let { BatteryReading(it, mainCharging) }, previousMain,
                BluetoothDevice.METADATA_MAIN_BATTERY, BluetoothDevice.METADATA_MAIN_CHARGING)
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing BLUETOOTH_PRIVILEGED for battery metadata", e)
        }
    }

    private fun publishReading(
        device: BluetoothDevice, reading: BatteryReading?, previous: BatteryReading?, levelKey: Int, chargingKey: Int,
    ) {
        if (reading != null || previous != null) {
            setIntMeta(device, levelKey, reading?.level ?: BluetoothDevice.BATTERY_LEVEL_UNKNOWN)
        }
        if (reading?.isCharging != null) {
            setBoolMeta(device, chargingKey, reading.isCharging)
        } else if (previous?.isCharging != null) {
            device.setMetadata(chargingKey, byteArrayOf())
        }
    }

    private fun setIntMeta(device: BluetoothDevice, key: Int, value: Int) {
        device.setMetadata(key, value.toString().toByteArray(Charsets.UTF_8))
    }

    private fun setBoolMeta(device: BluetoothDevice, key: Int, value: Boolean) {
        device.setMetadata(key, value.toString().toByteArray(Charsets.UTF_8))
    }

    private fun upsertTag(source: String, tag: String, value: String): String {
        val replacement = "<$tag>$value</$tag>"
        val regex = Regex("<$tag>.*?</$tag>")
        return if (regex.containsMatchIn(source)) {
            regex.replace(source, replacement)
        } else {
            source + replacement
        }
    }
}
