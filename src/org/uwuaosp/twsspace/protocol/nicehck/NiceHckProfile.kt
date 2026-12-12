/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol.nicehck

import android.bluetooth.BluetoothSocket
import org.uwuaosp.twsspace.R
import org.uwuaosp.twsspace.model.DeviceForm
import org.uwuaosp.twsspace.model.NoiseControlMode
import org.uwuaosp.twsspace.model.NoiseOption
import org.uwuaosp.twsspace.model.TwsDeviceState
import org.uwuaosp.twsspace.protocol.RfcommConfig
import org.uwuaosp.twsspace.protocol.TwsDeviceProfile
import java.util.UUID

/** No product ids are documented upstream; claim only its YUANDAO / OriG name families. */
internal object NiceHckProfile : TwsDeviceProfile {
    override val transport = RfcommConfig(
        listOf(UUID.fromString("0000a100-1000-8000-4e48-434b4354524c")),
    )

    val noiseOptions = listOf(
        NoiseOption(NoiseControlMode.OFF, null, 0, setOf(0)),
        NoiseOption(NoiseControlMode.TRANSPARENCY, null, 1, setOf(1)),
        NoiseOption(NoiseControlMode.NOISE_CANCELLATION, "normal", 2, setOf(2)),
        NoiseOption(NoiseControlMode.NOISE_CANCELLATION, "nicehck-deep", 3, setOf(3)),
        NoiseOption(NoiseControlMode.NOISE_CANCELLATION, "experimental", 0x10, setOf(0x10)),
        NoiseOption(NoiseControlMode.NOISE_CANCELLATION, "anti-wind", 0x11, setOf(0x11)),
    )

    fun find(name: String): NiceHckProfile? = takeIf {
        name.trim().startsWith("YUANDAO", ignoreCase = true) ||
            name.trim().startsWith("OriG", ignoreCase = true)
    }

    override fun initialState(address: String, bluetoothName: String) = TwsDeviceState(
        address = address,
        bluetoothName = bluetoothName,
        modelId = "nicehck-yuandao",
        marketingNameRes = R.string.model_nicehck_yuandao,
        brand = "NiceHCK",
        form = DeviceForm.EARBUDS,
        separateGamingMode = true,
    )

    override fun createSession(
        initialState: TwsDeviceState,
        socket: BluetoothSocket,
        onStateUpdate: (TwsDeviceState) -> Unit,
        onDisconnected: (String) -> Unit,
    ) = NiceHckProtocolSession(initialState, socket, onStateUpdate, onDisconnected)
}
