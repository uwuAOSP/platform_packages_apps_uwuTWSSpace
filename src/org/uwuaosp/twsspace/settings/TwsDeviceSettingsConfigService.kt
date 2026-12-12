/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.settings

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.android.settingslib.bluetooth.devicesettings.DeviceInfo
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingConfigOptions
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingId
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingItem
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingGroup
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingsConfig
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingsConfigServiceStatus
import com.android.settingslib.bluetooth.devicesettings.IDeviceSettingsConfigProviderService
import com.android.settingslib.bluetooth.devicesettings.IGetDeviceSettingsConfigCallback
import org.uwuaosp.twsspace.R
import org.uwuaosp.twsspace.bluetooth.TwsDeviceManager

/**
 * Exposes the Bluetooth Device Details layout configuration to AOSP Settings.
 * Preserves all AOSP built-in preference keys in their original order and inserts
 * TWS-specific controls right below the action buttons.
 */
class TwsDeviceSettingsConfigService : Service() {

    private val binder = object : IDeviceSettingsConfigProviderService.Stub() {
        override fun getDeviceSettingsConfig(
            device: DeviceInfo,
            callback: IGetDeviceSettingsConfigCallback,
        ) {
            respondWithConfig(device, callback)
        }

        override fun getDeviceSettingsConfigWithOptions(
            device: DeviceInfo,
            callback: IGetDeviceSettingsConfigCallback,
            options: DeviceSettingConfigOptions,
        ) {
            respondWithConfig(device, callback)
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    private fun respondWithConfig(
        device: DeviceInfo,
        callback: IGetDeviceSettingsConfigCallback,
    ) {
        TwsDeviceManager.init(this)
        val supported = TwsDeviceManager.devices.value.containsKey(device.bluetoothAddress)
        val mainItems = buildList {
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_UNKNOWN, "bluetooth_details_banner"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_GENERAL_BLUETOOTH_DEVICE_HEADER, "general_bluetooth_device_header"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_ADVANCED_HEADER, "advanced_bluetooth_device_header"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_LE_AUDIO_HEADER, "le_audio_bluetooth_device_header"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_HEARING_AID_PAIR_OTHER_BUTTON, "hearing_aid_pair_other_button"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_HEARING_AID_SPACE_LAYOUT, "hearing_aid_space_layout"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_ACTION_BUTTONS, "action_buttons"))

            if (supported) {
                add(providerItem(SETTING_ID_RECONNECT))
                add(providerItem(SETTING_ID_CONTROL_CONNECTING))
                add(providerItem(DeviceSettingId.DEVICE_SETTING_ID_ANC, GROUP_NOISE))
                add(providerItem(SETTING_ID_EQ, GROUP_SOUND))
                add(providerItem(SETTING_ID_CUSTOM_EQ, GROUP_SOUND))
                add(providerItem(SETTING_ID_GAIN, GROUP_SOUND))
                add(providerItem(SETTING_ID_BASS, GROUP_SOUND))
                add(providerItem(SETTING_ID_LDAC, GROUP_SOUND))
                add(providerItem(SETTING_ID_LHDC, GROUP_SOUND))
                add(providerItem(SETTING_ID_LC3, GROUP_SOUND))
                add(providerItem(SETTING_ID_SPATIAL, GROUP_SPATIAL))
                add(providerItem(SETTING_ID_IN_EAR, GROUP_FEATURES))
                add(providerItem(SETTING_ID_GAMING, GROUP_FEATURES))
                add(providerItem(SETTING_ID_LOW_LATENCY, GROUP_FEATURES))
                add(providerItem(SETTING_ID_WIND, GROUP_FEATURES))
                add(providerItem(SETTING_ID_DUAL, GROUP_FEATURES))
            }

            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_DEVICE_STYLUS, "device_stylus"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_UNKNOWN, "audio_sharing_control"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_BLUETOOTH_DEVICE_SLICE_CATEGORY, "bt_device_slice_category"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_DEVICE_COMPANION_APPS, "device_companion_apps"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_HEARING_DEVICE_GROUP, "hearing_device_group"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_BLUETOOTH_AUDIO_DEVICE_TYPE_GROUP, "bluetooth_audio_device_type_group"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_SPATIAL_AUDIO_GROUP, "spatial_audio_group"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_BLUETOOTH_PROFILES, "bluetooth_profiles"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_BLUETOOTH_EXTRA_OPTIONS, "bt_extra_options"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_BLUETOOTH_RELATED_TOOLS, "bluetooth_related_tools"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_DATA_SYNC_GROUP, "data_sync_group"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_KEYBOARD_SETTINGS, "keyboard_settings"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_GAME_CONTROLLER_SETTINGS, "game_controller_settings"))
            add(builtinItem(DeviceSettingId.DEVICE_SETTING_ID_DEVICE_DETAILS_FOOTER, "device_details_footer"))
        }

        callback.onResult(
            DeviceSettingsConfigServiceStatus(success = true),
            DeviceSettingsConfig(
                mainContentItems = mainItems,
                moreSettingsItems = emptyList(),
                settingGroups = listOf(
                    DeviceSettingGroup(getString(R.string.section_noise_control)),
                    DeviceSettingGroup(getString(R.string.section_sound)),
                    DeviceSettingGroup(getString(R.string.spatial_audio_title)),
                    DeviceSettingGroup(getString(R.string.section_features)),
                ),
            ),
        )
    }

    private fun builtinItem(id: Int, key: String): DeviceSettingItem =
        DeviceSettingItem(settingId = id, preferenceKey = key)

    private fun providerItem(id: Int, group: Int? = null): DeviceSettingItem =
        DeviceSettingItem(
            settingId = id,
            packageName = packageName,
            className = PROVIDER_CLASS,
            intentAction = PROVIDER_ACTION,
            groupIndex = group,
            isOptional = true,
        )

    companion object {
        const val SETTING_ID_IN_EAR = 1002
        const val SETTING_ID_SPATIAL = 1005
        const val SETTING_ID_BASS = 1006
        const val SETTING_ID_GAMING = 1007
        const val SETTING_ID_DUAL = 1008
        const val SETTING_ID_EQ = 1010
        const val SETTING_ID_RECONNECT = 1011
        const val SETTING_ID_CONTROL_CONNECTING = 1012
        const val SETTING_ID_LOW_LATENCY = 1013
        const val SETTING_ID_WIND = 1014
        const val SETTING_ID_LDAC = 1015
        const val SETTING_ID_LHDC = 1016
        const val SETTING_ID_LC3 = 1017
        const val SETTING_ID_GAIN = 1018
        const val SETTING_ID_CUSTOM_EQ = 1019

        private const val GROUP_NOISE = 0
        private const val GROUP_SOUND = 1
        private const val GROUP_SPATIAL = 2
        private const val GROUP_FEATURES = 3

        private const val PROVIDER_CLASS = "org.uwuaosp.twsspace.settings.TwsDeviceSettingsService"
        private const val PROVIDER_ACTION = "org.uwuaosp.twsspace.action.DEVICE_SETTINGS_PROVIDER"
    }
}
