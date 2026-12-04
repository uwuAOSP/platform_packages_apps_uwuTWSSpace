/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.uwuaosp.twsspace.model.ConnectionState
import org.uwuaosp.twsspace.model.DeviceToggle
import org.uwuaosp.twsspace.model.NoiseControlMode
import org.uwuaosp.twsspace.model.SpatialAudioMode
import org.uwuaosp.twsspace.model.TwsDeviceState
import org.uwuaosp.twsspace.protocol.oplus.OplusCatalog
import org.uwuaosp.twsspace.protocol.oplus.OplusModelDefinition
import org.uwuaosp.twsspace.protocol.oplus.OplusProtocolSession
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Central state & session manager for all supported OPPO & OnePlus Bluetooth devices.
 */
object TwsDeviceManager {
    private const val TAG = "TwsDeviceManager"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessions = ConcurrentHashMap<String, OplusProtocolSession>()
    private val connecting = ConcurrentHashMap.newKeySet<String>()

    private val _devices = MutableStateFlow<Map<String, TwsDeviceState>>(emptyMap())
    val devices: StateFlow<Map<String, TwsDeviceState>> = _devices.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        refreshBondedDevices()
    }

    fun refreshBondedDevices() {
        val ctx = appContext ?: return
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        if (!adapter.isEnabled) return

        val bonded = try {
            adapter.bondedDevices.orEmpty()
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot read bondedDevices", e)
            return
        }

        val supportedMap = LinkedHashMap<String, TwsDeviceState>()
        val toConnect = mutableListOf<BluetoothDevice>()
        for (device in bonded) {
            val def = resolveModel(device) ?: continue
            MetadataHelper.registerSettingsProvider(device)
            val existing = _devices.value[device.address]
            val bluetoothConnected = isDeviceConnected(device)
            supportedMap[device.address] = (existing ?: initialDisconnectedState(device, def))
                .copy(bluetoothConnected = bluetoothConnected)
            if (bluetoothConnected && !sessions.containsKey(device.address)) {
                toConnect.add(device)
            }
        }
        _devices.value = supportedMap
        toConnect.forEach(::connectDevice)
    }

    fun onDeviceConnected(device: BluetoothDevice) {
        val def = resolveModel(device) ?: return
        MetadataHelper.registerSettingsProvider(device)
        updateDeviceState(device.address) { current ->
            (current ?: initialDisconnectedState(device, def)).copy(bluetoothConnected = true)
        }
        connectDevice(device)
    }

    fun onDeviceDisconnected(address: String) {
        sessions.remove(address)?.close()
        connecting.remove(address)
        _devices.update { map ->
            val current = map[address] ?: return@update map
            map + (address to current.copy(
                bluetoothConnected = false,
                connectionState = ConnectionState.DISCONNECTED,
            ))
        }
    }

    fun onBluetoothOff() {
        sessions.keys.toList().forEach { addr ->
            sessions.remove(addr)?.close()
        }
        connecting.clear()
        _devices.update { map ->
            map.mapValues { (_, state) ->
                state.copy(bluetoothConnected = false, connectionState = ConnectionState.DISCONNECTED)
            }
        }
    }

    fun connectAddress(address: String) {
        val ctx = appContext ?: return
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (_: IllegalArgumentException) {
            return
        }
        if (device.bondState == BluetoothDevice.BOND_BONDED && isDeviceConnected(device)) {
            connectDevice(device)
        }
    }

    private fun connectDevice(device: BluetoothDevice) {
        val ctx = appContext ?: return
        val address = device.address
        val def = resolveModel(device) ?: return
        if (sessions.containsKey(address) || !connecting.add(address)) return

        scope.launch {
            try {
                updateDeviceState(address) {
                    (it ?: initialDisconnectedState(device, def)).copy(
                        bluetoothConnected = true,
                        connectionState = ConnectionState.CONNECTING,
                    )
                }
                val socket = openRfcommSocket(device, def.serviceUuids)
                if (socket == null) {
                    Log.w(TAG, "Could not open RFCOMM socket to $address")
                    updateDeviceState(address) {
                        (it ?: initialDisconnectedState(device, def)).copy(
                            connectionState = ConnectionState.DISCONNECTED,
                        )
                    }
                    return@launch
                }

                val session = OplusProtocolSession(
                    address = address,
                    bluetoothName = safeName(device),
                    model = def,
                    socket = socket,
                    onStateUpdate = { newState ->
                        _devices.update { map ->
                            val current = map[address] ?: return@update map
                            map + (address to newState.copy(bluetoothConnected = current.bluetoothConnected))
                        }
                        MetadataHelper.updateDeviceMetadata(ctx, device, newState)
                    },
                    onDisconnected = { addr ->
                        sessions.remove(addr)
                        _devices.update { map ->
                            val cur = map[addr] ?: return@update map
                            map + (addr to cur.copy(connectionState = ConnectionState.DISCONNECTED))
                        }
                    },
                )
                sessions[address] = session
                session.start()
            } finally {
                connecting.remove(address)
            }
        }
    }

    private fun openRfcommSocket(device: BluetoothDevice, uuids: List<UUID>): BluetoothSocket? {
        for (uuid in uuids) {
            var socket: BluetoothSocket? = null
            try {
                socket = device.createRfcommSocketToServiceRecord(uuid)
                socket.connect()
                return socket
            } catch (e: IOException) {
                Log.d(TAG, "RFCOMM connect failed for ${device.address} UUID $uuid: ${e.message}")
                try {
                    socket?.close()
                } catch (_: IOException) {
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "SecurityException connecting RFCOMM: ${e.message}")
                return null
            }
        }
        return null
    }

    fun setNoiseMode(address: String, mode: NoiseControlMode) =
        sessions[address]?.let { session -> scope.launch { session.setNoiseMode(mode) } }

    fun setNoiseIndex(address: String, setIndex: Int) =
        sessions[address]?.let { session -> scope.launch { session.setNoiseIndex(setIndex) } }

    fun setEqualizer(address: String, presetIndex: Int) =
        sessions[address]?.let { session -> scope.launch { session.setEqualizer(presetIndex) } }

    fun setSpatialMode(address: String, mode: SpatialAudioMode) =
        sessions[address]?.let { session -> scope.launch { session.setSpatialMode(mode) } }

    fun setInEarDetection(address: String, enabled: Boolean) = setFeature(
        address, DeviceToggle.IN_EAR_DETECTION, enabled,
    )

    fun setGamingMode(address: String, enabled: Boolean) =
        sessions[address]?.let { session -> scope.launch { session.setGamingMode(enabled) } }

    fun setDualConnection(address: String, enabled: Boolean) = setFeature(
        address, DeviceToggle.DUAL_CONNECTION, enabled,
    )

    fun setBassEngine(address: String, enabled: Boolean) = setFeature(
        address, DeviceToggle.BASS_ENGINE, enabled,
    )

    private fun setFeature(address: String, toggle: DeviceToggle, enabled: Boolean) =
        sessions[address]?.let { session ->
            scope.launch { session.setFeatureToggle(toggle.featureId, enabled) }
        }

    fun toggleFindEarbuds(address: String) {
        val session = sessions[address] ?: return
        val ringing = session.currentState.isRinging
        scope.launch { session.setFindEarbuds(!ringing) }
    }

    private fun resolveModel(device: BluetoothDevice): OplusModelDefinition? {
        val name = safeName(device)
        return OplusCatalog.findByBluetoothName(name)
    }

    private fun safeName(device: BluetoothDevice): String {
        return try {
            device.alias ?: device.name ?: device.address
        } catch (_: SecurityException) {
            device.address
        }
    }

    private fun isDeviceConnected(device: BluetoothDevice): Boolean {
        return try {
            device.isConnected
        } catch (_: Throwable) {
            false
        }
    }

    private fun initialDisconnectedState(
        device: BluetoothDevice,
        def: OplusModelDefinition,
    ): TwsDeviceState = TwsDeviceState(
        address = device.address,
        bluetoothName = safeName(device),
        modelId = def.modelId,
        marketingNameRes = def.marketingNameRes,
        brand = def.brand,
        isNeckband = def.isNeckband,
        connectionState = ConnectionState.DISCONNECTED,
        noiseModes = def.noiseModes,
        eqPresets = def.eqPresets,
        supportedSpatialModes = def.spatialModes,
        hasSpatialV2 = def.spatialModes.contains(SpatialAudioMode.HEAD_TRACKING),
        supportsBassEngine = def.supportsBassEngine,
        supportsInEarDetection = def.supportsInEarDetection,
        supportsGamingMode = def.supportsGamingMode,
        supportsDualConnection = def.supportsDualConnection,
        supportsFindEarbuds = def.supportsFindEarbuds,
    )

    private inline fun updateDeviceState(
        address: String,
        transform: (TwsDeviceState?) -> TwsDeviceState,
    ) {
        _devices.update { map ->
            map + (address to transform(map[address]))
        }
    }
}
