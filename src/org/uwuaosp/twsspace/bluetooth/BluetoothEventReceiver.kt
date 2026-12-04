/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.bluetooth

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BluetoothEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        TwsDeviceManager.init(context)

        when (action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                TwsDeviceManager.refreshBondedDevices()
                startServiceSafely(
                    context,
                    Intent(context, TwsSpaceService::class.java)
                        .setAction(TwsSpaceService.ACTION_REFRESH),
                )
            }
            BluetoothAdapter.ACTION_STATE_CHANGED -> {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                if (state == BluetoothAdapter.STATE_ON) {
                    TwsDeviceManager.refreshBondedDevices()
                    startServiceSafely(
                        context,
                        Intent(context, TwsSpaceService::class.java)
                            .setAction(TwsSpaceService.ACTION_REFRESH),
                    )
                } else if (state == BluetoothAdapter.STATE_OFF) {
                    TwsDeviceManager.onBluetoothOff()
                }
            }
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                val device = intent.getParcelableExtra(
                    BluetoothDevice.EXTRA_DEVICE,
                    BluetoothDevice::class.java,
                ) ?: return
                TwsDeviceManager.onDeviceConnected(device)
                startServiceSafely(
                    context,
                    Intent(context, TwsSpaceService::class.java)
                        .setAction(TwsSpaceService.ACTION_DEVICE_CONNECTED)
                        .putExtra(BluetoothDevice.EXTRA_DEVICE, device),
                )
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                val device = intent.getParcelableExtra(
                    BluetoothDevice.EXTRA_DEVICE,
                    BluetoothDevice::class.java,
                ) ?: return
                TwsDeviceManager.onDeviceDisconnected(device.address)
            }
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                val state = intent.getIntExtra(
                    BluetoothProfile.EXTRA_STATE,
                    BluetoothProfile.STATE_DISCONNECTED,
                )
                val device = intent.getParcelableExtra(
                    BluetoothDevice.EXTRA_DEVICE,
                    BluetoothDevice::class.java,
                ) ?: return
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    TwsDeviceManager.onDeviceConnected(device)
                    startServiceSafely(
                        context,
                        Intent(context, TwsSpaceService::class.java)
                            .setAction(TwsSpaceService.ACTION_DEVICE_CONNECTED)
                            .putExtra(BluetoothDevice.EXTRA_DEVICE, device),
                    )
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    TwsDeviceManager.onDeviceDisconnected(device.address)
                }
            }
        }
    }

    private fun startServiceSafely(context: Context, intent: Intent) {
        try {
            context.startService(intent)
        } catch (_: IllegalStateException) {
            // App may be in background; TwsDeviceManager already handles the event in-process.
        }
    }
}
