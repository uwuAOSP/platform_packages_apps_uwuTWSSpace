/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel

// OnePlus Buds Clip. Protocol data from the EncoDeck OppoCatalog.
internal val model06E410 = CatalogModel(
    productId = "06E410",
    brand = "OnePlus",
    form = "O1",
    names = listOf("OnePlus Buds Clip", "OnePlus Open Nobel"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = emptyList(),
    equalizer = listOf(CatalogEqualizer(11, 0, 0, 0, -1), CatalogEqualizer(34, 3, 0, 0, -1), CatalogEqualizer(14, 2, 0, 0, -1), CatalogEqualizer(30, 4, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = listOf(CatalogEqualizer(41, 1, 5, 130, -1)),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 4, "gameMode" to 1, "wearDetection" to 1, "multiDevicesConnect" to 2, "swiftPair" to 1, "voiceCommand" to 2, "highToneQuality" to 1, "spatialHiResMutex" to 1, "promptVolume" to 1, "findDevice" to 1, "spatialDescriptionType" to 4, "incomingCallControl" to 0, "deviceLostRemind" to 1, "controlAutoVolumeSupport" to 1, "collectLogs" to 1),
    lists = mapOf("spatialTypes" to listOf(0, 1)),
)
