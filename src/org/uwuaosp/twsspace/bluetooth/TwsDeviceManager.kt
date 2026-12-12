/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.bluetooth

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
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
import org.uwuaosp.twsspace.protocol.RfcommConfig
import org.uwuaosp.twsspace.protocol.TwsDeviceCatalog
import org.uwuaosp.twsspace.protocol.TwsDeviceProfile
import org.uwuaosp.twsspace.protocol.TwsProtocolSession
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Central state and session manager for supported Bluetooth audio devices.
 */
object TwsDeviceManager {
    private const val TAG = "TwsDeviceManager"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessions = ConcurrentHashMap<String, TwsProtocolSession>()
    private val connectionLock = Any()
    private val connectionJobs = ConcurrentHashMap<String, Job>()
    private val connectingSockets = ConcurrentHashMap<String, BluetoothSocket>()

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
            val def = resolveModel(device)
            if (def == null) {
                MetadataHelper.unregisterSettingsProvider(device)
                continue
            }
            MetadataHelper.registerSettingsProvider(device)
            val existing = _devices.value[device.address]
            val bluetoothConnected = isDeviceConnected(device)
            supportedMap[device.address] = (existing ?: initialDisconnectedState(device, def))
                .copy(bluetoothConnected = bluetoothConnected)
            if (bluetoothConnected && !sessions.containsKey(device.address)) {
                toConnect.add(device)
            }
        }
        synchronized(connectionLock) {
            (sessions.keys + connectionJobs.keys).filter { it !in supportedMap }.forEach { address ->
                connectionJobs.remove(address)?.cancel()
                connectingSockets.remove(address)?.let(::closeSocket)
                sessions.remove(address)?.close()
            }
            _devices.update { map ->
                supportedMap.mapValues { (address, state) ->
                    (map[address] ?: state).copy(bluetoothConnected = state.bluetoothConnected)
                }
            }
        }
        toConnect.forEach(::connectDevice)
    }

    fun onDeviceConnected(device: BluetoothDevice) {
        if (device.bondState != BluetoothDevice.BOND_BONDED) return
        val def = resolveModel(device)
        if (def == null) {
            MetadataHelper.unregisterSettingsProvider(device)
            return
        }
        MetadataHelper.registerSettingsProvider(device)
        updateDeviceState(device.address) { current ->
            (current ?: initialDisconnectedState(device, def)).copy(bluetoothConnected = true)
        }
        connectDevice(device)
    }

    fun onDeviceDisconnected(address: String) {
        synchronized(connectionLock) {
            connectionJobs.remove(address)?.cancel()
            connectingSockets.remove(address)?.let(::closeSocket)
            sessions.remove(address)?.close()
            _devices.update { map ->
                val current = map[address] ?: return@update map
                map + (address to current.copy(
                    bluetoothConnected = false,
                    connectionState = ConnectionState.DISCONNECTED,
                ))
            }
        }
    }

    fun onBluetoothOff() {
        synchronized(connectionLock) {
            connectionJobs.values.forEach { it.cancel() }
            connectionJobs.clear()
            connectingSockets.values.forEach(::closeSocket)
            connectingSockets.clear()
            sessions.keys.toList().forEach { addr ->
                sessions.remove(addr)?.close()
            }
            _devices.update { map ->
                map.mapValues { (_, state) ->
                    state.copy(bluetoothConnected = false, connectionState = ConnectionState.DISCONNECTED)
                }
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
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                synchronized(connectionLock) {
                    coroutineContext.ensureActive()
                    updateDeviceState(address) {
                        (it ?: initialDisconnectedState(device, def)).copy(
                            bluetoothConnected = true,
                            connectionState = ConnectionState.CONNECTING,
                        )
                    }
                }
                val socket = openRfcommSocket(device, def.transport)
                currentCoroutineContext().ensureActive()
                if (socket == null) {
                    Log.w(TAG, "Could not open RFCOMM socket to $address")
                    synchronized(connectionLock) {
                        if (connectionJobs[address] === coroutineContext.job && isActive) {
                            updateDeviceState(address) {
                                (it ?: initialDisconnectedState(device, def)).copy(
                                    connectionState = ConnectionState.DISCONNECTED,
                                )
                            }
                        }
                    }
                    return@launch
                }

                lateinit var session: TwsProtocolSession
                session = def.createSession(
                    initialState = def.initialState(address, safeName(device)),
                    socket = socket,
                    onStateUpdate = stateUpdate@{ newState ->
                        synchronized(connectionLock) {
                            if (sessions[address] !== session) return@stateUpdate
                            _devices.update { map ->
                                val current = map[address] ?: return@update map
                                map + (address to newState.copy(bluetoothConnected = current.bluetoothConnected))
                            }
                            MetadataHelper.updateDeviceMetadata(ctx, device, newState)
                        }
                    },
                    onDisconnected = disconnected@{ addr ->
                        synchronized(connectionLock) {
                            if (!sessions.remove(addr, session)) return@disconnected
                            _devices.update { map ->
                                val cur = map[addr] ?: return@update map
                                map + (addr to cur.copy(connectionState = ConnectionState.DISCONNECTED))
                            }
                        }
                    },
                )
                synchronized(connectionLock) {
                    connectingSockets.remove(address, socket)
                    if (!isActive || !isDeviceConnected(device)) {
                        session.close()
                        if (connectionJobs[address] === coroutineContext.job) {
                            updateDeviceState(address) {
                                (it ?: initialDisconnectedState(device, def)).copy(
                                    connectionState = ConnectionState.DISCONNECTED,
                                )
                            }
                        }
                    } else {
                        sessions[address] = session
                        session.start()
                    }
                }
            } finally {
                synchronized(connectionLock) {
                    if (connectionJobs.remove(address, coroutineContext.job)) {
                        connectingSockets.remove(address)?.let(::closeSocket)
                    }
                }
            }
        }
        synchronized(connectionLock) {
            if (sessions.containsKey(address) || connectionJobs.putIfAbsent(address, job) != null) {
                job.cancel()
                return
            }
            job.start()
        }
    }

    private suspend fun openRfcommSocket(device: BluetoothDevice, config: RfcommConfig): BluetoothSocket? {
        val factories: List<() -> BluetoothSocket> = config.serviceUuids.map { uuid ->
            {
                if (config.insecure) device.createInsecureRfcommSocketToServiceRecord(uuid)
                else device.createRfcommSocketToServiceRecord(uuid)
            }
        } + listOfNotNull(config.channel?.let { channel ->
            { createChannelSocket(device, channel, config.insecure) }
        })
        for (createSocket in factories) {
            var socket: BluetoothSocket? = null
            var timeoutJob: Job? = null
            try {
                currentCoroutineContext().ensureActive()
                socket = createSocket()
                val connectionContext = currentCoroutineContext()
                synchronized(connectionLock) {
                    connectionContext.ensureActive()
                    connectingSockets[device.address] = socket
                }
                val connectingSocket = socket
                timeoutJob = scope.launch {
                    delay(10_000L)
                    closeSocket(connectingSocket)
                }
                socket.connect()
                currentCoroutineContext().ensureActive()
                return socket
            } catch (e: IOException) {
                Log.d(TAG, "RFCOMM connect failed for ${device.address}: ${e.message}")
                socket?.let(::closeSocket)
                socket?.let { connectingSockets.remove(device.address, it) }
            } catch (e: SecurityException) {
                socket?.let(::closeSocket)
                Log.w(TAG, "SecurityException connecting RFCOMM: ${e.message}")
                return null
            } finally {
                timeoutJob?.cancel()
                if (!currentCoroutineContext().isActive) socket?.let(::closeSocket)
            }
        }
        return null
    }

    private fun createChannelSocket(device: BluetoothDevice, channel: Int, insecure: Boolean): BluetoothSocket {
        // The Bluetooth module does not expose fixed RFCOMM channels in its app stubs.
        val method = if (insecure) "createInsecureRfcommSocket" else "createRfcommSocket"
        return try {
            BluetoothDevice::class.java.getMethod(method, Int::class.javaPrimitiveType)
                .invoke(device, channel) as BluetoothSocket
        } catch (e: ReflectiveOperationException) {
            throw IOException("Cannot create RFCOMM socket on channel $channel", e.cause ?: e)
        }
    }

    private fun closeSocket(socket: BluetoothSocket) {
        try {
            socket.close()
        } catch (_: IOException) {
        }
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

    fun setFeature(address: String, toggle: DeviceToggle, enabled: Boolean) =
        sessions[address]?.let { session ->
            scope.launch { session.setFeature(toggle, enabled) }
        }

    fun setGain(address: String, level: Int) =
        sessions[address]?.let { session -> scope.launch { session.setGain(level) } }

    fun setCustomEqualizer(address: String, gainsTenths: List<Int>) =
        sessions[address]?.let { session -> scope.async { session.setCustomEqualizer(gainsTenths) } }

    fun toggleFindEarbuds(address: String) {
        val session = sessions[address] ?: return
        val ringing = session.currentState.isRinging
        scope.launch { session.setFindEarbuds(!ringing) }
    }

    private fun resolveModel(device: BluetoothDevice): TwsDeviceProfile? {
        return try {
            TwsDeviceCatalog.find(device.name.orEmpty()) ?: TwsDeviceCatalog.find(device.alias.orEmpty())
        } catch (_: SecurityException) {
            null
        }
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
        def: TwsDeviceProfile,
    ): TwsDeviceState = def.initialState(device.address, safeName(device))

    private inline fun updateDeviceState(
        address: String,
        transform: (TwsDeviceState?) -> TwsDeviceState,
    ) {
        _devices.update { map ->
            map + (address to transform(map[address]))
        }
    }
}
