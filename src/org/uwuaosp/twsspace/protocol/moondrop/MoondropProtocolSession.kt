/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: GPL-3.0-only
 */

package org.uwuaosp.twsspace.protocol.moondrop

import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.delay
import org.uwuaosp.twsspace.R
import org.uwuaosp.twsspace.model.BatteryReading
import org.uwuaosp.twsspace.model.BatteryState
import org.uwuaosp.twsspace.model.DeviceForm
import org.uwuaosp.twsspace.model.DeviceToggle
import org.uwuaosp.twsspace.model.EqPreset
import org.uwuaosp.twsspace.model.NoiseControlMode
import org.uwuaosp.twsspace.model.SpatialAudioMode
import org.uwuaosp.twsspace.model.TwsDeviceState
import org.uwuaosp.twsspace.protocol.RfcommProtocolSession
import java.util.concurrent.ConcurrentHashMap

internal class MoondropProtocolSession(
    private var profile: MoondropProfile,
    initialState: TwsDeviceState,
    socket: BluetoothSocket,
    onStateUpdate: (TwsDeviceState) -> Unit,
    onDisconnected: (String) -> Unit,
) : RfcommProtocolSession<GaiaFrame>(initialState, socket, onStateUpdate, onDisconnected) {
    private val decoder = GaiaFrameDecoder()
    private var features: Map<Int, Int>? = null
    private var batteryIds = if (profile.form == DeviceForm.EARBUDS) byteArrayOf(1, 2, 3) else byteArrayOf(0)
    private var presetIds: List<Int>? = null
    private var bandCount: Int? = null
    private var spatialEnabled: Boolean? = null
    private var trackingEnabled: Boolean? = null
    private val unavailableReads = mutableSetOf<Pair<Int, Int>>()
    private val availableReads = ConcurrentHashMap.newKeySet<Pair<Int, Int>>()
    private var refreshCount = 0

    override fun decode(bytes: ByteArray, count: Int) = decoder.push(bytes, count)

    override fun onUnsolicited(frame: GaiaFrame) {
        if (frame.type == 1 || frame.type == 2) apply(frame)
    }

    private fun has(feature: Int) = features?.containsKey(feature) != false

    override suspend fun initialize(): Boolean {
        val version = query(0, 5)?.payload?.toString(Charsets.UTF_8)?.trimEnd('\u0000')
            ?.takeIf { it.isNotBlank() && it.length <= 128 && it.none(Char::isISOControl) } ?: return false
        val resolved = query(0, 4)?.payload?.toString(Charsets.UTF_8)?.trimEnd('\u0000')
            ?.let(MoondropCatalog::find)
        if (resolved != null) {
            profile = resolved
            batteryIds = if (resolved.form == DeviceForm.EARBUDS) byteArrayOf(1, 2, 3) else byteArrayOf(0)
            updateState { resolved.initialState(it.address, it.bluetoothName).copy(connectionState = it.connectionState) }
        } else {
            // A Bluetooth alias alone cannot establish which ANC or PEQ write layout to use.
            profile = profile.copy(ancFeature = null, noiseOptions = emptyList(), peq = false)
        }
        updateState { it.copy(firmwareVersion = version) }
        val versions = linkedMapOf<Int, Int>()
        for (page in 0 until 16) {
            val response = query(0, if (page == 0) 1 else 2) ?: break
            val supported = GaiaFeatures.decode(response.payload) ?: break
            versions.putAll(supported.versions)
            if (!supported.more) {
                features = versions
                break
            }
        }
        if (has(13)) {
            query(13, 0)?.payload?.takeIf { it.isNotEmpty() && it.all { id -> id.toInt() in 0..3 } }
                ?.let { batteryIds = it.distinct().toByteArray() }
        }
        return true
    }

    override suspend fun refresh() {
        if (has(13)) {
            val response = query(13, 1, batteryIds) ?: query(13, 1)
            if (response != null) apply(response) else clearReading(13, 1)
        }
        profile.ancFeature?.takeIf(::has)?.let { feature ->
            val response = query(feature, 3)
            if (response != null) apply(response) else clearReading(feature, 3)
        }
        refreshEqualizer()
        for ((feature, command) in listOf(15 to 1, 16 to 1, 16 to 2, 16 to 5, 17 to 1, 20 to 1, 27 to 1)) {
            if (has(feature)) probe(feature, command)?.let(::apply)
        }
        if (has(18)) {
            probe(18, 1)?.let(::apply)
            probe(18, 3)?.let(::apply)
        }
        refreshCount++
    }

    private suspend fun query(feature: Int, command: Int, payload: ByteArray = byteArrayOf()): GaiaFrame? =
        request(GaiaFrame(feature, command, payload).encode()) {
            it.feature == feature && it.command == command && it.type in 2..3
        }?.takeIf { frame -> frame.type == 2 && validRead(frame) }

    private fun validRead(frame: GaiaFrame): Boolean {
        val value = frame.payload.singleOrNull()?.toInt()?.and(0xFF)
        return when (frame.feature to frame.command) {
            13 to 1 -> frame.payload.isNotEmpty() && frame.payload.size % 2 == 0 &&
                frame.payload.indices.step(2).map { frame.payload[it].toInt() and 0xFF }
                    .let { ids -> ids.all { it in 0..3 } && ids.distinct().size == ids.size }
            5 to 2 -> value != null && value in presetIds.orEmpty()
            15 to 1 -> value in 0..2
            16 to 1, 16 to 2, 16 to 5, 17 to 1, 18 to 1, 18 to 3, 20 to 1, 27 to 1 -> value in 0..1
            8 to 3, 32 to 3 -> (frame.payload.size == 1 || frame.feature == 8 && frame.payload.size in 4..5) &&
                profile.noiseOptions.any { (frame.payload[0].toInt() and 0xFF) in it.reportedIndices }
            else -> true
        }
    }

    private suspend fun probe(feature: Int, command: Int): GaiaFrame? {
        val key = feature to command
        if (key in unavailableReads && key !in availableReads && refreshCount % 5 != 0) return null
        return query(feature, command).also {
            if (it == null) {
                unavailableReads += key
                clearReading(feature, command)
            } else {
                unavailableReads -= key
            }
        }
    }

    @Synchronized
    private fun apply(frame: GaiaFrame) {
        if (!validRead(frame)) return
        availableReads += frame.feature to frame.command
        val payload = frame.payload
        if (frame.feature == 13 && frame.command == 1) {
            if (payload.isEmpty() || payload.size % 2 != 0) return
            updateState { state ->
                var battery = if (frame.type == 2) BatteryState() else state.battery
                for (i in payload.indices step 2) {
                    val id = payload[i].toInt() and 0xFF
                    val level = payload[i + 1].toInt() and 0xFF
                    val reading = level.takeIf { it <= 100 && (id !in 1..2 || it > 0) }?.let { BatteryReading(it) }
                    battery = when (id) {
                        0 -> battery.copy(main = reading)
                        1 -> battery.copy(left = reading)
                        2 -> battery.copy(right = reading)
                        3 -> battery.copy(case = reading)
                        else -> battery
                    }
                }
                state.copy(battery = battery)
            }
            return
        }
        if (frame.feature == profile.ancFeature && frame.command == 3 &&
            (payload.size == 1 || frame.feature == 8 && payload.size in 4..5)
        ) {
            val value = payload[0].toInt() and 0xFF
            val option = profile.noiseOptions.firstOrNull { value in it.reportedIndices }
            updateState { it.copy(
                noiseModes = profile.noiseOptions,
                currentNoiseMode = option?.mode,
                currentNoiseSetIndex = option?.setIndex,
            ) }
            return
        }
        if (payload.size != 1) return
        val value = payload[0].toInt() and 0xFF
        if (frame.feature == 5 && frame.command == 2) {
            updateState { it.copy(currentEqIndex = value.takeIf { id -> presetIds?.contains(id) == true }) }
            return
        }
        if (frame.feature == 15 && frame.command == 1 && value in 0..2) {
            // Gain order differs between models; show device level numbers instead of guessed low/high labels.
            updateState { it.copy(gainLevels = listOf(0, 1, 2), gainLevel = value) }
            return
        }
        if (value !in 0..1) return
        val enabled = value == 1
        updateState { state ->
            when (frame.feature to frame.command) {
                16 to 1 -> state.copy(lc3Enabled = enabled)
                16 to 2 -> state.copy(ldacEnabled = enabled)
                16 to 5 -> state.copy(lhdcEnabled = enabled)
                17 to 1 -> state.copy(supportsInEarDetection = true, inEarDetectionEnabled = enabled)
                20 to 1 -> state.copy(supportsDualConnection = true, dualConnectionEnabled = enabled)
                27 to 1 -> state.copy(supportsBassEngine = true, bassEngineEnabled = enabled)
                18 to 1, 18 to 3 -> {
                    if (frame.command == 1) spatialEnabled = enabled else trackingEnabled = enabled
                    state.copy(
                        supportedSpatialModes = if (18 to 3 in availableReads) SpatialAudioMode.entries
                            else listOf(SpatialAudioMode.OFF, SpatialAudioMode.FIXED),
                        currentSpatialMode = when (spatialEnabled) {
                            false -> SpatialAudioMode.OFF
                            true -> when (trackingEnabled) {
                                true -> SpatialAudioMode.HEAD_TRACKING
                                false -> SpatialAudioMode.FIXED
                                null -> SpatialAudioMode.FIXED.takeIf { 18 to 3 !in availableReads }
                            }
                            null -> null
                        },
                    )
                }
                else -> state
            }
        }
    }

    private suspend fun refreshEqualizer() {
        if (!has(5)) return
        if (presetIds == null) {
            val payload = query(5, 1)?.payload ?: return
            if (payload.size < 2 || (payload[0].toInt() and 0xFF) != payload.size - 1) return
            val ids = payload.drop(1).map { it.toInt() and 0xFF }
            if (ids.distinct().size != ids.size || ids.any { it !in 0..63 }) return
            presetIds = ids
            updateState { it.copy(eqPresets = ids.map { id ->
                EqPreset(id, id, when (id) {
                    0 -> R.string.noise_off
                    63 -> R.string.eq_custom
                    else -> R.string.eq_preset_number
                })
            }) }
        }
        val response = query(5, 2)
        if (response != null) apply(response) else clearReading(5, 2)
        if (profile.peq && 63 in presetIds.orEmpty()) {
            if (bandCount == null) {
                bandCount = query(5, 4)?.payload?.singleOrNull()?.toInt()?.takeIf { it in 1..10 }
            }
            readCurve()
        }
    }

    private suspend fun readCurve(): MoondropPeq? {
        val count = bandCount ?: return null
        val response = query(5, 5, byteArrayOf(0, (count - 1).toByte()))
        val curve = response?.payload?.let(MoondropPeq::decode)?.takeIf { it.bandCount == count }
        updateState { it.copy(customEqualizer = curve?.state) }
        return curve
    }

    override suspend fun setNoiseMode(mode: NoiseControlMode) {
        val option = currentState.noiseModes.firstOrNull { it.mode == mode } ?: return
        setNoiseIndex(option.setIndex)
    }

    override suspend fun setNoiseIndex(setIndex: Int) = operation {
        val feature = profile.ancFeature ?: return@operation
        if (currentState.currentNoiseMode == null || currentState.noiseModes.none { it.setIndex == setIndex }) return@operation
        if (!write(GaiaFrame(feature, 4, byteArrayOf(setIndex.toByte())).encode())) return@operation
        // EDGE has no SET acknowledgement and drops every command while switching ANC (~2 seconds).
        delay(2200L)
        var response = query(feature, 3)
        response?.let(::apply)
        if (currentState.currentNoiseSetIndex != setIndex) {
            delay(600L)
            response = query(feature, 3)
            response?.let(::apply)
        }
        if (response == null) clearReading(feature, 3)
    }

    override suspend fun setEqualizer(presetIndex: Int) = operation {
        if (currentState.currentEqIndex == null || presetIndex !in presetIds.orEmpty()) return@operation
        selectPreset(presetIndex)
    }

    private suspend fun selectPreset(presetIndex: Int) {
        if (!write(GaiaFrame(5, 3, byteArrayOf(presetIndex.toByte())).encode())) return
        delay(400L)
        val response = query(5, 2)
        if (response == null) clearReading(5, 2) else apply(response)
    }

    override suspend fun setFeature(toggle: DeviceToggle, enabled: Boolean) = operation {
        val command = when (toggle) {
            DeviceToggle.IN_EAR_DETECTION -> Triple(17, 1, 2).takeIf { currentState.inEarDetectionEnabled != null }
            DeviceToggle.DUAL_CONNECTION -> Triple(20, 1, 2).takeIf { currentState.dualConnectionEnabled != null }
            DeviceToggle.BASS_ENGINE -> Triple(27, 1, 2).takeIf { currentState.bassEngineEnabled != null }
            DeviceToggle.LDAC -> Triple(16, 2, 4).takeIf { currentState.ldacEnabled != null }
            DeviceToggle.LHDC -> Triple(16, 5, 6).takeIf { currentState.lhdcEnabled != null }
            DeviceToggle.LC3 -> Triple(16, 1, 3).takeIf { currentState.lc3Enabled != null }
            else -> null
        } ?: return@operation
        writeAndRead(command.first, command.second, command.third, if (enabled) 1 else 0)
        if (command.first == 16) {
            for (get in listOf(1, 2, 5).filter { it != command.second }) {
                if (16 to get in availableReads) {
                    val response = query(16, get)
                    if (response != null) apply(response) else clearReading(16, get)
                }
            }
        }
    }

    private suspend fun writeAndRead(feature: Int, get: Int, set: Int, value: Int) {
        if (!write(GaiaFrame(feature, set, byteArrayOf(value.toByte())).encode())) return
        delay(400L)
        val response = query(feature, get)
        if (response != null) apply(response) else clearReading(feature, get)
    }

    @Synchronized
    private fun clearReading(feature: Int, command: Int) {
        updateState { state ->
            when (feature to command) {
                13 to 1 -> state.copy(battery = BatteryState())
                8 to 3, 32 to 3 -> state.copy(currentNoiseMode = null, currentNoiseSetIndex = null)
                5 to 2 -> state.copy(currentEqIndex = null)
                15 to 1 -> state.copy(gainLevel = null)
                16 to 1 -> state.copy(lc3Enabled = null)
                16 to 2 -> state.copy(ldacEnabled = null)
                16 to 5 -> state.copy(lhdcEnabled = null)
                17 to 1 -> state.copy(inEarDetectionEnabled = null)
                20 to 1 -> state.copy(dualConnectionEnabled = null)
                27 to 1 -> state.copy(bassEngineEnabled = null)
                18 to 1, 18 to 3 -> {
                    if (command == 1) spatialEnabled = null else trackingEnabled = null
                    state.copy(currentSpatialMode = null)
                }
                else -> state
            }
        }
    }

    override suspend fun setSpatialMode(mode: SpatialAudioMode) = operation {
        if (currentState.currentSpatialMode == null || mode !in currentState.supportedSpatialModes) return@operation
        if (trackingEnabled != null) writeAndRead(18, 3, 4, if (mode == SpatialAudioMode.HEAD_TRACKING) 1 else 0)
        writeAndRead(18, 1, 2, if (mode == SpatialAudioMode.OFF) 0 else 1)
    }

    override suspend fun setGain(level: Int) = operation {
        if (level !in currentState.gainLevels || currentState.gainLevel == null) return@operation
        writeAndRead(15, 1, 2, level)
    }

    override suspend fun setCustomEqualizer(gainsTenths: List<Int>): Boolean = operation(false) {
        if (!profile.peq || currentState.currentEqIndex == null) return@operation false
        val visible = currentState.customEqualizer ?: return@operation false
        val fresh = readCurve() ?: return@operation false
        if (fresh.state.bands.map { it.frequencyHz } != visible.bands.map { it.frequencyHz }) return@operation false
        val bytes = fresh.withGains(gainsTenths) ?: return@operation false
        repeat(2) {
            if (!write(GaiaFrame(5, 6, bytes).encode())) return@operation false
            delay(500L)
            val actual = readCurve()
            if (actual?.encode()?.contentEquals(bytes) == true) {
                selectPreset(63)
                return@operation currentState.currentEqIndex == 63
            }
        }
        false
    }
}
