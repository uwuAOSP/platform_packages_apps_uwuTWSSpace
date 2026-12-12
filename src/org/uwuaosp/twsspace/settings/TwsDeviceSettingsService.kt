/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.settings

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.core.content.ContextCompat
import com.android.settingslib.bluetooth.devicesettings.ActionSwitchPreference
import com.android.settingslib.bluetooth.devicesettings.ActionSwitchPreferenceState
import com.android.settingslib.bluetooth.devicesettings.BannerPreference
import com.android.settingslib.bluetooth.devicesettings.ButtonInfo
import com.android.settingslib.bluetooth.devicesettings.DeviceInfo
import com.android.settingslib.bluetooth.devicesettings.DeviceSetting
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingId
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingIntentAction
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingPendingIntentAction
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingState
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingsProviderServiceStatus
import com.android.settingslib.bluetooth.devicesettings.IDeviceSettingsListener
import com.android.settingslib.bluetooth.devicesettings.IDeviceSettingsProviderService
import com.android.settingslib.bluetooth.devicesettings.MultiTogglePreference
import com.android.settingslib.bluetooth.devicesettings.MultiTogglePreferenceState
import com.android.settingslib.bluetooth.devicesettings.ToggleInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.uwuaosp.compose.settingslib.ConnectedChoiceExtras
import org.uwuaosp.twsspace.R
import org.uwuaosp.twsspace.bluetooth.TwsControlReconnectReceiver
import org.uwuaosp.twsspace.bluetooth.TwsDeviceManager
import org.uwuaosp.twsspace.model.ConnectionState
import org.uwuaosp.twsspace.model.DeviceToggle
import org.uwuaosp.twsspace.model.NoiseControlMode
import org.uwuaosp.twsspace.model.SpatialAudioMode
import org.uwuaosp.twsspace.model.TwsDeviceState
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_BASS
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_CONTROL_CONNECTING
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_CUSTOM_EQ
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_DUAL
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_EQ
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_GAMING
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_GAIN
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_IN_EAR
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_LDAC
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_LHDC
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_LC3
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_LOW_LATENCY
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_RECONNECT
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_SPATIAL
import org.uwuaosp.twsspace.settings.TwsDeviceSettingsConfigService.Companion.SETTING_ID_WIND
import org.uwuaosp.twsspace.ui.TwsOptionSheetActivity
import org.uwuaosp.twsspace.ui.TwsOptionSheet
import org.uwuaosp.twsspace.ui.label
import org.uwuaosp.twsspace.ui.noiseStrengthOptions
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Provides live device setting items and handles user interactions from AOSP Settings.
 */
class TwsDeviceSettingsService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val listeners = ConcurrentHashMap<IBinder, Pair<String, IDeviceSettingsListener>>()
    private val listenerJobs = ConcurrentHashMap<IBinder, Job>()
    private val pendingNoiseModes = ConcurrentHashMap.newKeySet<String>()

    private val iconOff: Bitmap by lazy { renderIconBitmap(R.drawable.ic_noise_off) }
    private val iconTransparency: Bitmap by lazy { renderIconBitmap(R.drawable.ic_noise_transparency) }
    private val iconAnc: Bitmap by lazy { renderIconBitmap(R.drawable.ic_noise_anc) }
    private val iconAdaptive: Bitmap by lazy { renderIconBitmap(R.drawable.ic_noise_adaptive) }
    private val iconInEar: Bitmap by lazy { renderMaterialIcon(Icons.Outlined.Hearing) }
    private val iconLowLatency: Bitmap by lazy { renderMaterialIcon(Icons.Outlined.Speed) }
    private val iconDualConnection: Bitmap by lazy { renderMaterialIcon(Icons.Outlined.Devices) }

    private val binder = object : IDeviceSettingsProviderService.Stub() {
        override fun getServiceStatus(): DeviceSettingsProviderServiceStatus =
            DeviceSettingsProviderServiceStatus(enabled = true)

        override fun registerDeviceSettingsListener(
            device: DeviceInfo,
            callback: IDeviceSettingsListener,
        ) {
            TwsDeviceManager.init(this@TwsDeviceSettingsService)
            val key = callback.asBinder()
            listeners[key] = device.bluetoothAddress to callback
            listenerJobs.remove(key)?.cancel()
            listenerJobs[key] = scope.launch {
                TwsDeviceManager.devices.collect { map ->
                    emitSettings(key, device.bluetoothAddress, callback, map[device.bluetoothAddress])
                }
            }
        }

        override fun unregisterDeviceSettingsListener(
            device: DeviceInfo,
            callback: IDeviceSettingsListener,
        ) {
            val key = callback.asBinder()
            listeners.remove(key)
            listenerJobs.remove(key)?.cancel()
        }

        override fun updateDeviceSettings(device: DeviceInfo, params: DeviceSettingState) {
            val address = device.bluetoothAddress
            val state = TwsDeviceManager.devices.value[address]
            if (params.settingId == DeviceSettingId.DEVICE_SETTING_ID_ANC) {
                val index = (params.preferenceState as? MultiTogglePreferenceState)?.state ?: return
                changeNoiseMode(address, state, index)
                return
            }
            val job = if (state?.connectionState == ConnectionState.CONNECTED) {
                val choice = (params.preferenceState as? MultiTogglePreferenceState)?.state
                val checked = (params.preferenceState as? ActionSwitchPreferenceState)?.checked
                when (params.settingId) {
                    SETTING_ID_SPATIAL -> choice?.let { state.supportedSpatialModes.getOrNull(it) }
                        ?.takeIf { state.currentSpatialMode in state.supportedSpatialModes }
                        ?.let { TwsDeviceManager.setSpatialMode(address, it) }
                    SETTING_ID_IN_EAR -> checked?.takeIf { state.supportsInEarDetection && state.inEarDetectionEnabled != null }
                        ?.let { TwsDeviceManager.setInEarDetection(address, it) }
                    SETTING_ID_GAMING -> checked?.takeIf { state.supportsGamingMode && state.gamingModeEnabled != null }
                        ?.let { TwsDeviceManager.setGamingMode(address, it) }
                    SETTING_ID_DUAL -> checked?.takeIf { state.supportsDualConnection && state.dualConnectionEnabled != null }
                        ?.let { TwsDeviceManager.setDualConnection(address, it) }
                    SETTING_ID_BASS -> checked?.takeIf { state.supportsBassEngine && state.bassEngineEnabled != null }
                        ?.let { TwsDeviceManager.setBassEngine(address, it) }
                    SETTING_ID_LOW_LATENCY -> checked?.takeIf { state.supportsLowLatency && state.lowLatencyEnabled != null }
                        ?.let { TwsDeviceManager.setFeature(address, DeviceToggle.LOW_LATENCY, it) }
                    SETTING_ID_WIND -> checked?.takeIf { state.supportsWindSuppression && state.windSuppressionEnabled != null }
                        ?.let { TwsDeviceManager.setFeature(address, DeviceToggle.WIND_SUPPRESSION, it) }
                    SETTING_ID_LDAC -> checked?.takeIf { state.ldacEnabled != null }
                        ?.let { TwsDeviceManager.setFeature(address, DeviceToggle.LDAC, it) }
                    SETTING_ID_LHDC -> checked?.takeIf { state.lhdcEnabled != null }
                        ?.let { TwsDeviceManager.setFeature(address, DeviceToggle.LHDC, it) }
                    SETTING_ID_LC3 -> checked?.takeIf { state.lc3Enabled != null }
                        ?.let { TwsDeviceManager.setFeature(address, DeviceToggle.LC3, it) }
                    else -> null
                }
            } else null
            // Settings disables the segmented buttons on click, even when the value won't change.
            scope.launch {
                job?.join()
                reemitForAddress(address)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        super.onDestroy()
        listenerJobs.values.forEach { it.cancel() }
        listenerJobs.clear()
        listeners.clear()
        scope.cancel()
    }

    private fun reemitForAddress(address: String) {
        val state = TwsDeviceManager.devices.value[address]
        listeners.forEach { (key, entry) ->
            if (entry.first == address) {
                emitSettings(key, address, entry.second, state)
            }
        }
    }

    private fun emitSettings(
        key: IBinder,
        address: String,
        callback: IDeviceSettingsListener,
        state: TwsDeviceState?,
    ) {
        val settings = buildSettingsForDevice(state)
        try {
            callback.onDeviceSettingsChanged(settings)
        } catch (_: Exception) {
            listeners.remove(key)
            listenerJobs.remove(key)?.cancel()
        }
    }

    private fun noiseModes(state: TwsDeviceState) =
        NoiseControlMode.entries.filter { mode -> state.noiseModes.any { it.mode == mode } }

    private fun changeNoiseMode(address: String, state: TwsDeviceState?, index: Int) {
        if (state?.connectionState != ConnectionState.CONNECTED || state.currentNoiseMode == null) return
        val mode = noiseModes(state).getOrNull(index) ?: return
        if (mode == state.currentNoiseMode || !pendingNoiseModes.add(address)) return
        scope.launch {
            try {
                reemitForAddress(address)
                TwsDeviceManager.setNoiseMode(address, mode)?.join()
            } finally {
                pendingNoiseModes.remove(address)
                reemitForAddress(address)
            }
        }
    }

    private fun noiseChoiceExtras(state: TwsDeviceState, mode: NoiseControlMode): Bundle {
        if (state.noiseStrengthOptions(mode).size < 2) return Bundle.EMPTY
        val intent = TwsOptionSheetActivity.createIntent(this, state.address, TwsOptionSheet.NOISE_STRENGTH)
            .setData(Uri.fromParts("tws-noise-strength", state.address, mode.name))
        val action = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return Bundle().apply {
            putParcelable(ConnectedChoiceExtras.RESELECT_ACTION, action)
            putString(ConnectedChoiceExtras.ACTION_LABEL, getString(R.string.noise_level_title))
            if (mode == NoiseControlMode.NOISE_CANCELLATION) {
                putString(ConnectedChoiceExtras.HINT_ID, "noise_strength")
                putString(ConnectedChoiceExtras.HINT_TEXT, getString(R.string.noise_level_hint))
            }
        }
    }

    private fun buildSettingsForDevice(state: TwsDeviceState?): List<DeviceSetting> = buildList {
        if (state == null) return@buildList
        val connected = state.connectionState == ConnectionState.CONNECTED
        if (state.bluetoothConnected && !connected) {
            add(reconnectEntry(state))
        }
        val modes = noiseModes(state)
        val selectedMode = modes.indexOf(state.currentNoiseMode)
        if (modes.isNotEmpty()) {
            add(segments(DeviceSettingId.DEVICE_SETTING_ID_ANC, R.string.section_noise_control,
                modes.map { mode ->
                    val (label, icon) = when (mode) {
                        NoiseControlMode.OFF -> R.string.noise_off to iconOff
                        NoiseControlMode.TRANSPARENCY -> R.string.noise_transparency to iconTransparency
                        NoiseControlMode.NOISE_CANCELLATION -> R.string.noise_anc to iconAnc
                        NoiseControlMode.ADAPTIVE -> R.string.noise_adaptive to iconAdaptive
                    }
                    toggle(label, icon, noiseChoiceExtras(state, mode))
                }, selectedMode, connected && selectedMode >= 0 && state.address !in pendingNoiseModes))
        }
        if (state.eqPresets.isNotEmpty()) {
            val preset = state.eqPresets.firstOrNull { it.protocolIndex == state.currentEqIndex }
            add(sheetEntry(SETTING_ID_EQ, TwsOptionSheet.EQUALIZER, state,
                preset?.label(this@TwsDeviceSettingsService)))
        }
        state.customEqualizer?.let { curve ->
            add(sheetEntry(SETTING_ID_CUSTOM_EQ, TwsOptionSheet.CUSTOM_EQUALIZER, state,
                getString(R.string.eq_custom_summary, curve.bands.size)))
        }
        if (state.gainLevels.isNotEmpty()) {
            add(sheetEntry(SETTING_ID_GAIN, TwsOptionSheet.GAIN, state,
                state.gainLevel?.let { getString(R.string.gain_level_number, it + 1) }))
        }
        if (state.supportedSpatialModes.isNotEmpty()) {
            add(segments(SETTING_ID_SPATIAL, R.string.spatial_audio_title,
                state.supportedSpatialModes.map { mode ->
                    when (mode) {
                        SpatialAudioMode.OFF -> toggle(R.string.spatial_off, iconOff)
                        SpatialAudioMode.FIXED -> toggle(R.string.spatial_fixed, iconAnc)
                        SpatialAudioMode.HEAD_TRACKING -> toggle(R.string.spatial_head_tracking, iconAdaptive)
                    }
                }, state.supportedSpatialModes.indexOf(state.currentSpatialMode),
                connected && state.currentSpatialMode != null))
        }
        if (state.supportsBassEngine) add(switch(SETTING_ID_BASS,
            if (state.modelId.startsWith("moondrop-")) R.string.bass_boost_title else R.string.bass_engine_title,
            R.string.bass_engine_summary, state.bassEngineEnabled, connected))
        if (state.supportsInEarDetection) add(switch(SETTING_ID_IN_EAR, R.string.in_ear_detection_title,
            R.string.in_ear_detection_summary, state.inEarDetectionEnabled, connected, iconInEar))
        if (state.supportsGamingMode) add(switch(SETTING_ID_GAMING,
            if (state.separateGamingMode) R.string.separate_gaming_mode_title else R.string.gaming_mode_title,
            if (state.separateGamingMode) R.string.separate_gaming_mode_summary else R.string.gaming_mode_summary,
            state.gamingModeEnabled, connected, iconLowLatency))
        if (state.supportsLowLatency) add(switch(SETTING_ID_LOW_LATENCY, R.string.gaming_mode_title,
            R.string.gaming_mode_summary, state.lowLatencyEnabled, connected, iconLowLatency))
        if (state.supportsWindSuppression) add(switch(SETTING_ID_WIND, R.string.wind_suppression_title,
            R.string.wind_suppression_summary, state.windSuppressionEnabled, connected))
        if (state.supportsDualConnection) add(switch(SETTING_ID_DUAL, R.string.dual_connection_title,
            R.string.dual_connection_summary, state.dualConnectionEnabled, connected, iconDualConnection))
        if (state.ldacEnabled != null) add(switch(SETTING_ID_LDAC, R.string.codec_ldac,
            R.string.codec_ldac_summary, state.ldacEnabled, connected))
        if (state.lhdcEnabled != null) add(switch(SETTING_ID_LHDC, R.string.codec_lhdc,
            R.string.codec_lhdc_summary, state.lhdcEnabled, connected))
        if (state.lc3Enabled != null) add(switch(SETTING_ID_LC3, R.string.codec_lc3,
            R.string.codec_lc3_summary, state.lc3Enabled, connected))
    }

    private fun reconnectEntry(state: TwsDeviceState): DeviceSetting {
        val connecting = state.connectionState == ConnectionState.CONNECTING
        val preference = BannerPreference.Builder()
            .setTitle(getString(if (connecting) R.string.control_connecting else R.string.control_disconnected))
            .setMessage(getString(R.string.control_connection_summary))
        if (!connecting) {
            val action = DeviceSettingPendingIntentAction.Builder()
                .setPendingIntent(TwsControlReconnectReceiver.createAction(this, state.address))
                .build()
            preference.setPositiveButtonInfo(
                ButtonInfo.Builder()
                    .setLabel(getString(R.string.control_reconnect))
                    .setAction(action)
                    .build(),
            )
        }
        // Settings reuses banners without clearing old buttons, so give the progress row its own ID.
        val id = if (connecting) SETTING_ID_CONTROL_CONNECTING else SETTING_ID_RECONNECT
        return DeviceSetting.Builder().setSettingId(id)
            .setPreference(preference.build()).build()
    }

    private fun sheetEntry(
        id: Int, sheet: TwsOptionSheet, state: TwsDeviceState, summary: String?,
    ): DeviceSetting = DeviceSetting.Builder().setSettingId(id).setPreference(
        ActionSwitchPreference.Builder()
            .setTitle(getString(sheet.titleRes))
            .setSummary(
                if (state.connectionState == ConnectionState.DISCONNECTED) {
                    getString(R.string.status_disconnected)
                } else {
                    summary ?: getString(sheet.unknownRes)
                },
            )
            .setAction(DeviceSettingIntentAction.Builder()
                .setIntent(TwsOptionSheetActivity.createIntent(this, state.address, sheet))
                .build())
            .build(),
    ).build()

    private fun toggle(label: Int, icon: Bitmap, extras: Bundle = Bundle.EMPTY): ToggleInfo =
        ToggleInfo.Builder().setLabel(getString(label)).setIcon(icon).setExtras(extras).build()

    private fun segments(
        id: Int, title: Int, options: List<ToggleInfo>, selected: Int, enabled: Boolean,
    ): DeviceSetting {
        val hasSelection = selected in options.indices
        val builder = MultiTogglePreference.Builder()
            .setTitle(getString(title))
            // The parcelable rejects -1. Settings clears the selection for disabled rows,
            // so index 0 is only a placeholder and is not shown as the current mode.
            .setState(if (hasSelection) selected else 0)
            .setIsActive(hasSelection)
            .setAllowChangingState(enabled && hasSelection)
        options.forEach { builder.addToggleInfo(it) }
        return DeviceSetting.Builder().setSettingId(id).setPreference(builder.build()).build()
    }

    private fun switch(
        id: Int, title: Int, summary: Int, checked: Boolean?, connected: Boolean, icon: Bitmap? = null,
    ) =
        DeviceSetting.Builder().setSettingId(id).setPreference(
            ActionSwitchPreference.Builder()
                .setTitle(getString(title))
                .setSummary(getString(if (checked == null) R.string.setting_value_unknown else summary))
                .setIcon(icon)
                .setHasSwitch(true)
                .setChecked(checked == true)
                .setAllowedChangingState(connected && checked != null)
                .build(),
        ).build()

    private fun renderIconBitmap(resId: Int): Bitmap {
        val drawable = ContextCompat.getDrawable(this, resId)
        val size = 48
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        if (drawable != null) {
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
        }
        return bitmap
    }

    /** Converts the flat, filled Material glyphs into the monochrome bitmap Settings can tint. */
    private fun renderMaterialIcon(icon: ImageVector): Bitmap {
        val metrics = resources.displayMetrics
        val size = (24 * metrics.density).roundToInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bitmap.density = metrics.densityDpi
        val canvas = Canvas(bitmap)
        canvas.scale(size / icon.viewportWidth, size / icon.viewportHeight)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        for (node in icon.root) {
            if (node is VectorPath) {
                val path = PathParser().addPathNodes(node.pathData).toPath()
                path.fillType = node.pathFillType
                canvas.drawPath(path.asAndroidPath(), paint)
            }
        }
        return bitmap
    }
}
