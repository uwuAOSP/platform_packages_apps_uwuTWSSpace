/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.bluetooth

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Handles the explicit reconnect action issued to Bluetooth Settings. */
class TwsControlReconnectReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val address = intent.data?.schemeSpecificPart ?: return
        TwsDeviceManager.init(context)
        TwsDeviceManager.connectAddress(address)
    }

    companion object {
        internal fun createAction(context: Context, address: String): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, TwsControlReconnectReceiver::class.java)
                    .setData(Uri.fromParts("tws-reconnect", address, null)),
                PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
