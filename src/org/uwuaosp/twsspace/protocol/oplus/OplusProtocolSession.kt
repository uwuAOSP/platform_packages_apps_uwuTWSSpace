/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol.oplus

import android.bluetooth.BluetoothSocket
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.uwuaosp.twsspace.model.ConnectionState
import org.uwuaosp.twsspace.model.DeviceToggle
import org.uwuaosp.twsspace.model.NoiseControlMode
import org.uwuaosp.twsspace.model.SpatialAudioMode
import org.uwuaosp.twsspace.model.TwsDeviceState
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages one live RFCOMM Oplus/HeyMelody protocol session for a connected headset.
 */
internal class OplusProtocolSession(
    private val address: String,
    private val bluetoothName: String,
    private var model: OplusModelDefinition,
    private val socket: BluetoothSocket,
    private val onStateUpdate: (TwsDeviceState) -> Unit,
    private val onDisconnected: (String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()
    private val seqAllocator = OplusSequenceAllocator()
    private val decoder = OplusFrameDecoder()
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<OplusFrame>>()

    private var readJob: Job? = null
    private var keepAliveJob: Job? = null

    @Volatile
    var currentState: TwsDeviceState = initialState(ConnectionState.CONNECTING)
        private set

    private fun initialState(connState: ConnectionState): TwsDeviceState = TwsDeviceState(
        address = address,
        bluetoothName = bluetoothName,
        modelId = model.modelId,
        marketingNameRes = model.marketingNameRes,
        brand = model.brand,
        isNeckband = model.isNeckband,
        connectionState = connState,
        noiseModes = model.noiseModes,
        eqPresets = model.eqPresets,
        supportedSpatialModes = model.spatialModes,
        hasSpatialV2 = model.spatialModes.contains(SpatialAudioMode.HEAD_TRACKING),
        supportsBassEngine = model.supportsBassEngine,
        supportsInEarDetection = model.supportsInEarDetection,
        supportsGamingMode = model.supportsGamingMode,
        supportsDualConnection = model.supportsDualConnection,
        supportsFindEarbuds = model.supportsFindEarbuds,
    )

    fun start() {
        updateState { it.copy(connectionState = ConnectionState.CONNECTING) }
        readJob = scope.launch {
            readLoop()
        }
        scope.launch {
            if (initializeProtocol()) {
                startKeepAlive()
            } else {
                Log.w(TAG, "Protocol handshake failed for $address")
                close()
            }
        }
    }

    private suspend fun handshake(): Boolean {
        repeat(3) { attempt ->
            val resp = sendRequest(OplusCommand.HANDSHAKE, ByteArray(0), timeoutMs = 4000L)
            if (resp != null && OplusParsers.isAckOk(resp, OplusCommand.HANDSHAKE)) return true
            if (attempt < 2) delay(300L)
        }
        return false
    }

    private suspend fun initializeProtocol(): Boolean {
        if (!handshake()) return false

        // Refine model by 24-bit Product ID if available.
        sendRequest(OplusCommand.QUERY_PRODUCT_ID, ByteArray(0))?.let { resp ->
            OplusParsers.parseProductId(resp)?.let { pid ->
                val resolved = OplusCatalog.findByProductId(pid)
                if (resolved != null && resolved.modelId != model.modelId) {
                    model = resolved
                    updateState {
                        initialState(it.connectionState).copy(
                            battery = it.battery,
                            productIdHex = "%06X".format(pid),
                        )
                    }
                } else {
                    updateState { it.copy(productIdHex = "%06X".format(pid)) }
                }
            }
        }

        // The session can accept commands now. Each control still waits for its own value.
        updateState { it.copy(connectionState = ConnectionState.CONNECTED) }
        if (model.noiseModes.isNotEmpty()) {
            queryNoiseControl()
        }
        queryBattery()
        if (model.eqPresets.isNotEmpty()) {
            queryEqualizer()
        }
        queryFeatures()
        if (model.spatialModes.isNotEmpty()) {
            querySpatialType()
        }

        // Subscribe to battery, wear state, and noise control events.
        sendRequest(
            OplusCommand.SUBSCRIBE_EVENTS,
            byteArrayOf(
                0x03,
                OplusEventCode.BATTERY.toByte(),
                OplusEventCode.WEAR_STATE.toByte(),
                OplusEventCode.NOISE_CONTROL.toByte(),
            ),
        )

        // Optional information must not delay interactive controls.
        queryFirmware()

        // Report host capabilities (minimal).
        sendRequest(
            OplusCommand.SET_HOST_CAPABILITIES,
            byteArrayOf(0x00),
            sequence = OplusSequenceAllocator.FIXED_SET,
        )
        return true
    }

    private suspend fun readLoop() {
        val buf = ByteArray(1024)
        try {
            val input = socket.inputStream
            while (scope.isActive) {
                val read = input.read(buf)
                if (read < 0) break
                if (read == 0) continue
                val frames = decoder.push(buf, read)
                for (frame in frames) {
                    handleIncomingFrame(frame)
                }
            }
        } catch (e: IOException) {
            Log.d(TAG, "RFCOMM read ended for $address: ${e.message}")
        } finally {
            close()
        }
    }

    private fun handleIncomingFrame(frame: OplusFrame) {
        if (frame.isResponse) {
            val key = correlationKey(frame.baseCommand, frame.sequence)
            pending.remove(key)?.complete(frame)
            return
        }

        when (frame.command) {
            OplusCommand.TIME_REQUEST -> {
                val sec = (System.currentTimeMillis() / 1000L).toInt()
                val reply = byteArrayOf(
                    0x00,
                    (sec and 0xFF).toByte(),
                    ((sec ushr 8) and 0xFF).toByte(),
                    ((sec ushr 16) and 0xFF).toByte(),
                    ((sec ushr 24) and 0xFF).toByte(),
                )
                scope.launch {
                    writeFrame(OplusFrame(OplusCommand.responseOf(OplusCommand.TIME_REQUEST), frame.sequence, reply))
                }
            }
            OplusCommand.DEVICE_EVENT -> {
                OplusParsers.parseBattery(frame)?.let { battery ->
                    updateState { it.copy(battery = battery) }
                }
                OplusParsers.parseNoiseReport(frame)?.let { report ->
                    if (report.subtype == 1) applyNoiseBitmap(report.bitmap)
                }
            }
            OplusCommand.FEATURE_CHANGED_NOTIFICATION -> {
                OplusParsers.parseFeatureStatus(frame)?.let(::applyFeatureValues)
            }
            OplusCommand.EQUALIZER_CHANGED_NOTIFICATION -> {
                OplusParsers.parseEqualizer(frame)?.let { eq ->
                    updateState { it.copy(currentEqIndex = eq) }
                }
            }
            OplusCommand.SPATIAL_AUDIO_NOTIFICATION -> {
                OplusParsers.parseSpatialType(frame)?.let { mode ->
                    updateState { it.copy(currentSpatialMode = mode) }
                }
            }
        }
    }

    private fun startKeepAlive() {
        keepAliveJob?.cancel()
        keepAliveJob = scope.launch {
            while (isActive) {
                delay(30_000L)
                queryBattery()
            }
        }
    }

    suspend fun queryBattery() {
        sendRequest(OplusCommand.QUERY_BATTERY, ByteArray(0), sequence = OplusSequenceAllocator.FIXED_QUERY)?.let { resp ->
            OplusParsers.parseBattery(resp)?.let { battery ->
                updateState { it.copy(battery = battery) }
            }
        }
    }

    private suspend fun queryFirmware() {
        sendRequest(OplusCommand.QUERY_FIRMWARE, ByteArray(0))?.let { resp ->
            OplusParsers.parseVersions(resp)?.let { ver ->
                updateState { it.copy(firmwareVersion = ver) }
            }
        }
    }

    private suspend fun queryNoiseControl() {
        sendRequest(OplusCommand.QUERY_NOISE_CONTROL, byteArrayOf(0x01, 0x01))?.let { resp ->
            OplusParsers.parseNoiseReport(resp)?.let { report ->
                if (report.subtype == 1) applyNoiseBitmap(report.bitmap)
            }
        }
    }

    private suspend fun queryFeatures() {
        val ids = model.featureStatusIds
        if (ids.isEmpty()) return
        val payload = ByteArray(1 + ids.size)
        payload[0] = ids.size.toByte()
        ids.forEachIndexed { idx, id -> payload[1 + idx] = id.toByte() }
        sendRequest(OplusCommand.QUERY_FEATURE_STATUS, payload)?.let { resp ->
            OplusParsers.parseFeatureStatus(resp)?.let(::applyFeatureValues)
        }
    }

    private suspend fun queryEqualizer() {
        sendRequest(OplusCommand.QUERY_EQUALIZER, ByteArray(0))?.let { resp ->
            OplusParsers.parseEqualizer(resp)?.let { eq ->
                updateState { it.copy(currentEqIndex = eq) }
            }
        }
    }

    private suspend fun querySpatialType() {
        sendRequest(OplusCommand.QUERY_SPATIAL_TYPE, ByteArray(0))?.let { resp ->
            OplusParsers.parseSpatialType(resp)?.let { mode ->
                updateState { it.copy(currentSpatialMode = mode) }
            }
        }
    }

    suspend fun setNoiseMode(mode: NoiseControlMode) {
        val option = model.noiseModes.firstOrNull { it.mode == mode } ?: return
        val targetIndex = model.noiseModeParents[mode] ?: option.setIndex
        setNoiseIndex(targetIndex)
    }

    suspend fun setNoiseIndex(setIndex: Int) {
        if (setIndex !in 0..31 ||
            (setIndex !in model.noiseModeParents.values && model.noiseModes.none {
                it.setIndex == setIndex
            })
        ) return
        val payload = ByteArray(3 + setIndex / 8)
        payload[0] = 0x01
        payload[1] = 0x01
        payload[2 + setIndex / 8] = (1 shl (setIndex % 8)).toByte()
        val resp = sendRequest(
            OplusCommand.SET_NOISE_CONTROL,
            payload,
        )
        if (resp != null && OplusParsers.isAckOk(resp, OplusCommand.SET_NOISE_CONTROL) &&
            currentState.currentNoiseSetIndex != setIndex
        ) {
            // Some headsets report the new level before the ACK. Don't wait for a second read.
            queryNoiseControl()
        }
    }

    suspend fun setEqualizer(presetIndex: Int) {
        if (model.eqPresets.none { it.protocolIndex == presetIndex }) return
        val resp = sendRequest(
            OplusCommand.SET_EQUALIZER,
            byteArrayOf(presetIndex.toByte()),
            sequence = OplusSequenceAllocator.FIXED_SET,
        )
        if (resp != null && OplusParsers.isAckOk(resp, OplusCommand.SET_EQUALIZER)) {
            queryEqualizer()
        }
    }

    suspend fun setSpatialMode(mode: SpatialAudioMode) {
        if (currentState.hasSpatialV2) {
            val resp = sendRequest(
                OplusCommand.SET_SPATIAL_AUDIO,
                byteArrayOf(mode.wireValue.toByte()),
                sequence = OplusSequenceAllocator.FIXED_SET,
            )
            if (resp != null && OplusParsers.isAckOk(resp, OplusCommand.SET_SPATIAL_AUDIO)) {
                updateState { it.copy(currentSpatialMode = mode) }
            }
        } else {
            setFeatureToggle(DeviceToggle.SPATIAL_V1.featureId, mode != SpatialAudioMode.OFF)
        }
    }

    suspend fun setFeatureToggle(featureId: Int, enabled: Boolean) {
        val value = if (enabled) 0x01 else 0x00
        val resp = sendRequest(
            OplusCommand.SET_FEATURE,
            byteArrayOf(featureId.toByte(), value.toByte()),
            sequence = OplusSequenceAllocator.FIXED_SET,
        )
        if (resp != null && OplusParsers.isAckOk(resp, OplusCommand.SET_FEATURE)) {
            applyFeatureValues(listOf(OplusFeatureValue(featureId, value)))
        }
    }

    suspend fun setGamingMode(enabled: Boolean) {
        setFeatureToggle(model.gamingFeatureId, enabled)
        if (model.gamingFeatureId == DeviceToggle.GAMING_MASTER.featureId) {
            setFeatureToggle(DeviceToggle.GAMING_MODE.featureId, enabled)
        }
    }

    suspend fun setFindEarbuds(ringing: Boolean) {
        val payload = if (ringing) byteArrayOf(0x01, 0x01) else byteArrayOf(0x00, 0x00)
        val resp = sendRequest(
            OplusCommand.FIND_EARBUDS,
            payload,
            sequence = OplusSequenceAllocator.FIXED_SET,
        )
        if (resp != null && OplusParsers.isAckOk(resp, OplusCommand.FIND_EARBUDS)) {
            updateState { it.copy(isRinging = ringing) }
        }
    }

    private fun applyNoiseBitmap(bitmap: Int) {
        val matched = model.noiseModes.firstOrNull { opt ->
            opt.reportedIndices.any { idx -> (bitmap and (1 shl idx)) != 0 }
        } ?: return
        updateState {
            it.copy(
                currentNoiseSetIndex = matched.setIndex,
                currentNoiseMode = matched.mode,
            )
        }
    }

    private fun applyFeatureValues(values: List<OplusFeatureValue>) {
        updateState { state ->
            var next = state
            for (fv in values) {
                val enabled = fv.value != 0
                when (fv.featureId) {
                    DeviceToggle.IN_EAR_DETECTION.featureId ->
                        next = next.copy(inEarDetectionEnabled = enabled)
                    DeviceToggle.GAMING_MODE.featureId,
                    DeviceToggle.GAMING_MASTER.featureId ->
                        next = next.copy(gamingModeEnabled = enabled)
                    DeviceToggle.DUAL_CONNECTION.featureId ->
                        next = next.copy(dualConnectionEnabled = enabled)
                    DeviceToggle.BASS_ENGINE.featureId ->
                        next = next.copy(bassEngineEnabled = enabled)
                    DeviceToggle.SPATIAL_V1.featureId ->
                        if (!next.hasSpatialV2) {
                            next = next.copy(
                                currentSpatialMode = if (enabled) SpatialAudioMode.FIXED else SpatialAudioMode.OFF,
                            )
                        }
                }
            }
            next
        }
    }

    private suspend fun sendRequest(
        command: Int,
        payload: ByteArray,
        sequence: Byte = seqAllocator.next(),
        timeoutMs: Long = 3000L,
    ): OplusFrame? {
        val deferred = CompletableDeferred<OplusFrame>()
        val key = correlationKey(command, sequence)
        pending[key] = deferred
        val frame = OplusFrame(command, sequence, payload)
        if (!writeFrame(frame)) {
            pending.remove(key)
            return null
        }
        val result = withTimeoutOrNull(timeoutMs) { deferred.await() }
        pending.remove(key)
        return result
    }

    private suspend fun writeFrame(frame: OplusFrame): Boolean = writeMutex.withLock {
        try {
            val out = socket.outputStream
            for (chunk in frame.encodeLinkFrames()) {
                out.write(chunk)
            }
            out.flush()
            true
        } catch (e: IOException) {
            Log.w(TAG, "RFCOMM write failed for $address: ${e.message}")
            false
        }
    }

    private fun correlationKey(baseCommand: Int, sequence: Byte): Int =
        (baseCommand shl 8) or (sequence.toInt() and 0xFF)

    @Synchronized
    private fun updateState(transform: (TwsDeviceState) -> TwsDeviceState) {
        val updated = transform(currentState)
        currentState = updated
        onStateUpdate(updated)
    }

    fun close() {
        if (currentState.connectionState != ConnectionState.DISCONNECTED) {
            updateState { it.copy(connectionState = ConnectionState.DISCONNECTED) }
        }
        pending.values.forEach { it.cancel() }
        pending.clear()
        keepAliveJob?.cancel()
        readJob?.cancel()
        try {
            socket.close()
        } catch (_: IOException) {
        }
        scope.cancel()
        onDisconnected(address)
    }

    companion object {
        private const val TAG = "OplusProtocolSession"
    }
}
