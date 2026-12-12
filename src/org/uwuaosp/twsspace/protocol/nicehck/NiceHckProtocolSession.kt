/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol.nicehck

import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.delay
import org.uwuaosp.twsspace.R
import org.uwuaosp.twsspace.model.BatteryReading
import org.uwuaosp.twsspace.model.BatteryState
import org.uwuaosp.twsspace.model.DeviceToggle
import org.uwuaosp.twsspace.model.EqPreset
import org.uwuaosp.twsspace.model.NoiseControlMode
import org.uwuaosp.twsspace.model.TwsDeviceState
import org.uwuaosp.twsspace.protocol.RfcommProtocolSession
import java.util.concurrent.ConcurrentHashMap

internal class NiceHckProtocolSession(
    initialState: TwsDeviceState,
    socket: BluetoothSocket,
    onStateUpdate: (TwsDeviceState) -> Unit,
    onDisconnected: (String) -> Unit,
) : RfcommProtocolSession<NiceHckFrame>(initialState, socket, onStateUpdate, onDisconnected) {
    private val decoder = NiceHckFrameDecoder()
    private var firmwareMain = -1
    private var firmwareSub = -1
    private val unavailableReads = mutableSetOf<Int>()
    private val availableReads = ConcurrentHashMap.newKeySet<Int>()
    private var refreshCount = 0

    override fun decode(bytes: ByteArray, count: Int) = decoder.push(bytes, count)

    override fun onUnsolicited(frame: NiceHckFrame) {
        apply(frame)
    }

    override suspend fun initialize(): Boolean {
        val version = query(0x0003) ?: return false
        if (version.payload.size != 2) return false
        firmwareSub = version.payload[0].toInt() and 0xFF
        firmwareMain = version.payload[1].toInt() and 0xFF
        updateState { it.copy(firmwareVersion = "$firmwareMain.$firmwareSub") }
        return true
    }

    override suspend fun refresh() {
        for (opcode in listOf(0x0005, 0x0101, 0x0107, 0x0108, 0x0106, 0x0105, 0x0109, 0x01E1)) {
            if (opcode in unavailableReads && opcode !in CORE_READS && opcode !in availableReads &&
                refreshCount % 5 != 0
            ) continue
            val response = query(opcode)
            if (response == null) {
                unavailableReads += opcode
                clearReading(opcode)
            } else {
                unavailableReads -= opcode
                apply(response)
            }
        }
        refreshCount++
    }

    private suspend fun query(opcode: Int): NiceHckFrame? =
        request(NiceHckFrame(opcode).encode()) { it.opcode == opcode }?.takeIf(::validRead)

    private fun validRead(frame: NiceHckFrame): Boolean = when (frame.opcode) {
        0x0003 -> frame.payload.size == 2
        0x0005 -> frame.payload.size == 3
        0x0101 -> frame.payload.singleOrNull()?.toInt()?.and(0xFF) in NiceHckProfile.noiseOptions.map { it.setIndex }
        0x0107 -> firmwareMain >= 0 && frame.payload.singleOrNull()?.toInt()?.and(0xFF) in 0 until presetCount
        0x0108, 0x0106, 0x0105, 0x0109, 0x01E1 -> frame.payload.singleOrNull()?.toInt() in 0..1
        else -> false
    }

    private fun clearReading(opcode: Int) {
        updateState { state ->
            when (opcode) {
                0x0005 -> state.copy(battery = BatteryState())
                0x0101 -> state.copy(currentNoiseMode = null, currentNoiseSetIndex = null)
                0x0107 -> state.copy(currentEqIndex = null)
                0x0108 -> state.copy(gamingModeEnabled = null)
                0x0106 -> state.copy(lowLatencyEnabled = null)
                0x0105 -> state.copy(dualConnectionEnabled = null)
                0x0109 -> state.copy(inEarDetectionEnabled = null)
                0x01E1 -> state.copy(windSuppressionEnabled = null)
                else -> state
            }
        }
    }

    private val presetCount: Int
        get() = if (firmwareMain > 4 || firmwareMain == 4 && firmwareSub >= 8) 7 else 5

    private fun apply(frame: NiceHckFrame) {
        if (!validRead(frame)) return
        availableReads += frame.opcode
        val payload = frame.payload
        if (frame.opcode == 0x0005) {
            if (payload.size != 3) return
            fun reading(index: Int) = (payload[index].toInt() and 0xFF)
                .takeIf { it in 0..100 }?.let { BatteryReading(it) }
            updateState { state ->
                state.copy(battery = BatteryState(
                    left = reading(0),
                    right = reading(1),
                    // Upstream reports 0 when the case cannot be read. Do not invent a charge level.
                    case = reading(2)?.takeIf { it.level > 0 },
                ))
            }
            return
        }
        if (payload.size != 1) return
        val value = payload[0].toInt() and 0xFF
        when (frame.opcode) {
            0x0101 -> {
                val option = NiceHckProfile.noiseOptions.firstOrNull { it.setIndex == value }
                updateState { it.copy(
                    noiseModes = if (option == null) it.noiseModes else NiceHckProfile.noiseOptions,
                    currentNoiseMode = option?.mode,
                    currentNoiseSetIndex = option?.setIndex,
                ) }
            }
            0x0107 -> {
                // Official English names are not available; retain numbered labels.
                updateState { it.copy(
                    eqPresets = (0 until presetCount).map { index -> EqPreset(index, index + 1, R.string.eq_preset_number) },
                    currentEqIndex = value.takeIf { it in 0 until presetCount },
                ) }
            }
            else -> {
                if (value !in 0..1) return
                val enabled = value == 1
                updateState { state ->
                    when (frame.opcode) {
                        0x0108 -> state.copy(supportsGamingMode = true, gamingModeEnabled = enabled)
                        0x0106 -> state.copy(supportsLowLatency = true, lowLatencyEnabled = enabled)
                        0x0105 -> state.copy(supportsDualConnection = true, dualConnectionEnabled = enabled)
                        0x0109 -> state.copy(supportsInEarDetection = true, inEarDetectionEnabled = enabled)
                        0x01E1 -> state.copy(supportsWindSuppression = true, windSuppressionEnabled = enabled)
                        else -> state
                    }
                }
            }
        }
    }

    override suspend fun setNoiseMode(mode: NoiseControlMode) {
        val option = currentState.noiseModes.firstOrNull { it.mode == mode } ?: return
        setNoiseIndex(option.setIndex)
    }

    override suspend fun setNoiseIndex(setIndex: Int) = operation {
        if (currentState.currentNoiseMode == null || currentState.noiseModes.none { it.setIndex == setIndex }) return@operation
        writeAndRead(0x0201, byteArrayOf(setIndex.toByte(), 0), 0x0101)
    }

    override suspend fun setEqualizer(presetIndex: Int) = operation {
        if (currentState.currentEqIndex == null || currentState.eqPresets.none { it.protocolIndex == presetIndex }) return@operation
        writeAndRead(0x0207, byteArrayOf(presetIndex.toByte()), 0x0107)
    }

    override suspend fun setFeature(toggle: DeviceToggle, enabled: Boolean) = operation {
        val query = when (toggle) {
            DeviceToggle.GAMING_MODE -> 0x0108.takeIf { currentState.gamingModeEnabled != null }
            DeviceToggle.LOW_LATENCY -> 0x0106.takeIf { currentState.lowLatencyEnabled != null }
            DeviceToggle.DUAL_CONNECTION -> 0x0105.takeIf { currentState.dualConnectionEnabled != null }
            DeviceToggle.IN_EAR_DETECTION -> 0x0109.takeIf { currentState.inEarDetectionEnabled != null }
            DeviceToggle.WIND_SUPPRESSION -> 0x01E1.takeIf { currentState.windSuppressionEnabled != null }
            else -> null
        } ?: return@operation
        writeAndRead(query + 0x0100, byteArrayOf(if (enabled) 1 else 0), query)
    }

    private suspend fun writeAndRead(opcode: Int, payload: ByteArray, query: Int) {
        if (!write(NiceHckFrame(opcode, payload).encode())) return
        delay(150L)
        val response = query(query)
        if (response != null) apply(response) else clearReading(query)
    }

    private companion object {
        val CORE_READS = setOf(0x0005, 0x0101, 0x0107)
    }
}
