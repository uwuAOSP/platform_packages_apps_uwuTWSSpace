/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.bluetooth

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.util.Log
import org.uwuaosp.twsspace.model.TwsDeviceState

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

            if (!state.isNeckband) {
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
            }

            val bat = state.battery
            bat.left?.let {
                setIntMeta(device, BluetoothDevice.METADATA_UNTETHERED_LEFT_BATTERY, it.level)
                setBoolMeta(device, BluetoothDevice.METADATA_UNTETHERED_LEFT_CHARGING, it.isCharging)
            }
            bat.right?.let {
                setIntMeta(device, BluetoothDevice.METADATA_UNTETHERED_RIGHT_BATTERY, it.level)
                setBoolMeta(device, BluetoothDevice.METADATA_UNTETHERED_RIGHT_CHARGING, it.isCharging)
            }
            bat.case?.let {
                setIntMeta(device, BluetoothDevice.METADATA_UNTETHERED_CASE_BATTERY, it.level)
                setBoolMeta(device, BluetoothDevice.METADATA_UNTETHERED_CASE_CHARGING, it.isCharging)
            }

            val mainLevel = bat.main?.level ?: listOfNotNull(bat.left?.level, bat.right?.level).minOrNull()
            val mainCharging = bat.main?.isCharging ?: ((bat.left?.isCharging == true) && (bat.right?.isCharging == true))
            if (mainLevel != null) {
                setIntMeta(device, BluetoothDevice.METADATA_MAIN_BATTERY, mainLevel)
                setBoolMeta(device, BluetoothDevice.METADATA_MAIN_CHARGING, mainCharging)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing BLUETOOTH_PRIVILEGED for battery metadata", e)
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
