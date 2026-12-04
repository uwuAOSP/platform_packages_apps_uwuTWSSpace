/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.bluetooth

import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.os.IBinder

/**
 * Lightweight background service that keeps [TwsDeviceManager] active while
 * supported headsets are connected.
 */
class TwsSpaceService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        TwsDeviceManager.init(this)
        when (intent?.action) {
            ACTION_DEVICE_CONNECTED -> {
                val device = intent.getParcelableExtra(
                    BluetoothDevice.EXTRA_DEVICE,
                    BluetoothDevice::class.java,
                )
                if (device != null) {
                    TwsDeviceManager.onDeviceConnected(device)
                } else {
                    TwsDeviceManager.refreshBondedDevices()
                }
            }
            ACTION_DEVICE_DISCONNECTED -> {
                val device = intent.getParcelableExtra(
                    BluetoothDevice.EXTRA_DEVICE,
                    BluetoothDevice::class.java,
                )
                if (device != null) {
                    TwsDeviceManager.onDeviceDisconnected(device.address)
                }
            }
            ACTION_REFRESH -> TwsDeviceManager.refreshBondedDevices()
        }
        return START_STICKY
    }

    companion object {
        const val ACTION_DEVICE_CONNECTED = "org.uwuaosp.twsspace.ACTION_DEVICE_CONNECTED"
        const val ACTION_DEVICE_DISCONNECTED = "org.uwuaosp.twsspace.ACTION_DEVICE_DISCONNECTED"
        const val ACTION_REFRESH = "org.uwuaosp.twsspace.ACTION_REFRESH"
    }
}
