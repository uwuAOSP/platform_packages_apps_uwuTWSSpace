/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol

import android.bluetooth.BluetoothSocket
import org.uwuaosp.twsspace.model.DeviceToggle
import org.uwuaosp.twsspace.model.NoiseControlMode
import org.uwuaosp.twsspace.model.SpatialAudioMode
import org.uwuaosp.twsspace.model.TwsDeviceState
import java.util.UUID

internal interface TwsProtocolSession {
    val currentState: TwsDeviceState
    fun start()
    fun close()
    suspend fun setNoiseMode(mode: NoiseControlMode)
    suspend fun setNoiseIndex(setIndex: Int)
    suspend fun setEqualizer(presetIndex: Int)
    suspend fun setFeature(toggle: DeviceToggle, enabled: Boolean)
    suspend fun setSpatialMode(mode: SpatialAudioMode) {}
    suspend fun setGamingMode(enabled: Boolean) = setFeature(DeviceToggle.GAMING_MODE, enabled)
    suspend fun setFindEarbuds(ringing: Boolean) {}
    suspend fun setGain(level: Int) {}
    suspend fun setCustomEqualizer(gainsTenths: List<Int>): Boolean = false
}

internal data class RfcommConfig(
    val serviceUuids: List<UUID>,
    val insecure: Boolean = false,
    val channel: Int? = null,
)

internal interface TwsDeviceProfile {
    val transport: RfcommConfig
    fun initialState(address: String, bluetoothName: String): TwsDeviceState
    fun createSession(
        initialState: TwsDeviceState,
        socket: BluetoothSocket,
        onStateUpdate: (TwsDeviceState) -> Unit,
        onDisconnected: (String) -> Unit,
    ): TwsProtocolSession
}
