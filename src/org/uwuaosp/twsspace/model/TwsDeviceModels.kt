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
enum class SpatialAudioMode {
    OFF,
    FIXED,
    HEAD_TRACKING,
}

enum class DeviceForm {
    EARBUDS,
    NECKBAND,
    HEADPHONES,
}

/** Battery reading for a single component (left, right, case, or main). */
data class BatteryReading(
    val level: Int,
    val isCharging: Boolean? = null,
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
enum class DeviceToggle {
    IN_EAR_DETECTION,
    GAMING_MODE,
    LOW_LATENCY,
    DUAL_CONNECTION,
    BASS_ENGINE,
    WIND_SUPPRESSION,
    LDAC,
    LHDC,
    LC3,
}

/** Live state snapshot for one Bluetooth audio device. */
data class TwsDeviceState(
    val address: String,
    val bluetoothName: String,
    val modelId: String,
    @param:StringRes val marketingNameRes: Int,
    val brand: String,
    val form: DeviceForm,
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
    val customEqualizer: CustomEqualizer? = null,
    val supportedSpatialModes: List<SpatialAudioMode> = emptyList(),
    val currentSpatialMode: SpatialAudioMode? = null,
    val hasSpatialV2: Boolean = false,
    val supportsBassEngine: Boolean = false,
    val bassEngineEnabled: Boolean? = null,
    val supportsInEarDetection: Boolean = false,
    val inEarDetectionEnabled: Boolean? = null,
    val supportsGamingMode: Boolean = false,
    val gamingModeEnabled: Boolean? = null,
    val separateGamingMode: Boolean = false,
    val supportsLowLatency: Boolean = false,
    val lowLatencyEnabled: Boolean? = null,
    val supportsWindSuppression: Boolean = false,
    val windSuppressionEnabled: Boolean? = null,
    val supportsDualConnection: Boolean = false,
    val dualConnectionEnabled: Boolean? = null,
    val ldacEnabled: Boolean? = null,
    val lhdcEnabled: Boolean? = null,
    val lc3Enabled: Boolean? = null,
    val gainLevel: Int? = null,
    val gainLevels: List<Int> = emptyList(),
    val supportsFindEarbuds: Boolean = false,
    val isRinging: Boolean = false,
)
