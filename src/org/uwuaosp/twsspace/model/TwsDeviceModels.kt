/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.model

import androidx.annotation.StringRes

/** Brand-agnostic connection state for a managed TWS audio device. */
enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
}

/** Top-level noise control modes. */
enum class NoiseControlMode {
    OFF,
    TRANSPARENCY,
    NOISE_CANCELLATION,
    ADAPTIVE,
}

/** Spatial audio mode. */
enum class SpatialAudioMode(val wireValue: Int) {
    OFF(0),
    FIXED(1),
    HEAD_TRACKING(2);

    companion object {
        fun fromWire(value: Int): SpatialAudioMode =
            entries.firstOrNull { it.wireValue == value } ?: OFF
    }
}

/** Battery reading for a single component (left, right, case, or main). */
data class BatteryReading(
    val level: Int,
    val isCharging: Boolean,
)

/** Combined battery state across components. */
data class BatteryState(
    val left: BatteryReading? = null,
    val right: BatteryReading? = null,
    val case: BatteryReading? = null,
    val main: BatteryReading? = null,
) {
    val hasAny: Boolean
        get() = left != null || right != null || case != null || main != null
}

/** Noise control option supported by a device model. */
data class NoiseOption(
    val mode: NoiseControlMode,
    val levelId: String?,
    val setIndex: Int,
    val reportedIndices: Set<Int>,
)

/** Equalizer preset supported by a device model. */
data class EqPreset(
    val protocolIndex: Int,
    val modeType: Int,
    val titleRes: Int,
)

/** Feature toggle identifiers shared across device models. */
enum class DeviceToggle(val featureId: Int) {
    IN_EAR_DETECTION(0x04),
    GAMING_MODE(0x06),
    GAMING_MASTER(0x28),
    DUAL_CONNECTION(0x11),
    BASS_ENGINE(0x1D),
    SPATIAL_V1(0x1B),
    HI_RES(0x18),
}

/** Live state snapshot for one Bluetooth audio device. */
data class TwsDeviceState(
    val address: String,
    val bluetoothName: String,
    val modelId: String,
    @param:StringRes val marketingNameRes: Int,
    val brand: String,
    val isNeckband: Boolean,
    val bluetoothConnected: Boolean = false,
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val battery: BatteryState = BatteryState(),
    val firmwareVersion: String? = null,
    val productIdHex: String? = null,
    val noiseModes: List<NoiseOption> = emptyList(),
    val currentNoiseSetIndex: Int? = null,
    val currentNoiseMode: NoiseControlMode? = null,
    val eqPresets: List<EqPreset> = emptyList(),
    val currentEqIndex: Int? = null,
    val supportedSpatialModes: List<SpatialAudioMode> = emptyList(),
    val currentSpatialMode: SpatialAudioMode? = null,
    val hasSpatialV2: Boolean = false,
    val supportsBassEngine: Boolean = false,
    val bassEngineEnabled: Boolean? = null,
    val supportsInEarDetection: Boolean = false,
    val inEarDetectionEnabled: Boolean? = null,
    val supportsGamingMode: Boolean = false,
    val gamingModeEnabled: Boolean? = null,
    val supportsDualConnection: Boolean = false,
    val dualConnectionEnabled: Boolean? = null,
    val supportsFindEarbuds: Boolean = false,
    val isRinging: Boolean = false,
)
