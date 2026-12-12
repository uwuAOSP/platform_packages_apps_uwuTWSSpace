/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol

import android.bluetooth.BluetoothSocket
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.uwuaosp.twsspace.model.ConnectionState
import org.uwuaosp.twsspace.model.TwsDeviceState
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/** One request at a time; writes and their readback also exclude polling and discovery. */
internal abstract class RfcommProtocolSession<F>(
    initialState: TwsDeviceState,
    private val socket: BluetoothSocket,
    private val onStateUpdate: (TwsDeviceState) -> Unit,
    private val onDisconnected: (String) -> Unit,
) : TwsProtocolSession {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val operations = Mutex()
    private val closed = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val responseLock = Any()
    private var pending: Pair<(F) -> Boolean, CompletableDeferred<F>>? = null

    @Volatile
    final override var currentState: TwsDeviceState = initialState
        private set

    protected abstract fun decode(bytes: ByteArray, count: Int): List<F>
    protected abstract fun onUnsolicited(frame: F)
    protected abstract suspend fun initialize(): Boolean
    protected abstract suspend fun refresh()

    final override fun start() {
        if (closed.get() || !started.compareAndSet(false, true)) return
        updateState { it.copy(connectionState = ConnectionState.CONNECTING) }
        scope.launch {
            try {
                val bytes = ByteArray(1024)
                val input = socket.inputStream
                while (isActive) {
                    val count = input.read(bytes)
                    if (count < 0) break
                    for (frame in decode(bytes, count)) {
                        val waiter = synchronized(responseLock) {
                            pending?.takeIf { it.first(frame) }?.also { pending = null }?.second
                        }
                        if (waiter != null) waiter.complete(frame) else onUnsolicited(frame)
                    }
                }
            } catch (e: IOException) {
                Log.d(TAG, "Control read ended: ${e.message}")
            } finally {
                close()
            }
        }
        scope.launch {
            try {
                if (!operations.withLock { initialize() }) {
                    close()
                    return@launch
                }
                updateState { it.copy(connectionState = ConnectionState.CONNECTED) }
                operations.withLock { refresh() }
                while (isActive) {
                    delay(30_000L)
                    operations.withLock { refresh() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Control initialization or refresh failed", e)
                close()
            }
        }
    }

    protected suspend fun operation(action: suspend () -> Unit) = operation(Unit, action)

    protected suspend fun <T> operation(unavailable: T, action: suspend () -> T): T =
        operations.withLock {
            if (!closed.get() && currentState.connectionState == ConnectionState.CONNECTED) action() else unavailable
        }

    protected suspend fun request(
        bytes: ByteArray,
        timeoutMs: Long = 2000L,
        matches: (F) -> Boolean,
    ): F? {
        if (closed.get()) return null
        val response = CompletableDeferred<F>()
        synchronized(responseLock) {
            if (closed.get()) return null
            check(pending == null)
            pending = matches to response
        }
        try {
            if (!write(bytes)) return null
            return withTimeoutOrNull(timeoutMs) { response.await() }
        } finally {
            synchronized(responseLock) {
                if (pending?.second === response) pending = null
            }
        }
    }

    protected fun write(bytes: ByteArray): Boolean {
        if (closed.get()) return false
        return try {
            socket.outputStream.apply {
                write(bytes)
                flush()
            }
            true
        } catch (e: IOException) {
            Log.w(TAG, "Control write failed: ${e.message}")
            close()
            false
        }
    }

    @Synchronized
    protected fun updateState(transform: (TwsDeviceState) -> TwsDeviceState) {
        if (closed.get()) return
        currentState = transform(currentState)
        onStateUpdate(currentState)
    }

    final override fun close() {
        if (!closed.compareAndSet(false, true)) return
        synchronized(responseLock) {
            pending?.second?.cancel()
            pending = null
        }
        try {
            socket.close()
        } catch (_: IOException) {
        }
        scope.cancel()
        onDisconnected(currentState.address)
    }

    private companion object {
        const val TAG = "TwsRfcommSession"
    }
}
