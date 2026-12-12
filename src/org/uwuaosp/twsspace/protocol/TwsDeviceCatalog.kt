/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol

import org.uwuaosp.twsspace.flags.Flags
import org.uwuaosp.twsspace.protocol.moondrop.MoondropCatalog
import org.uwuaosp.twsspace.protocol.nicehck.NiceHckProfile
import org.uwuaosp.twsspace.protocol.oplus.OplusCatalog

internal object TwsDeviceCatalog {
    fun find(name: String): TwsDeviceProfile? {
        OplusCatalog.findByBluetoothName(name)?.let { return it }
        if (!Flags.uwuTwsspaceExperimentalDevices()) return null
        return MoondropCatalog.find(name) ?: NiceHckProfile.find(name)
    }
}
