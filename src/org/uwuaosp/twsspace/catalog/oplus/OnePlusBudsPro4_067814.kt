/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel
import org.uwuaosp.twsspace.protocol.oplus.CatalogNoiseNode

// OnePlus Buds Pro 4. Protocol data from the EncoDeck OppoCatalog.
internal val model067814 = CatalogModel(
    productId = "067814",
    brand = "OnePlus",
    form = "T1",
    names = listOf("OnePlus Buds Pro 4", "OnePlus Buds Bohr"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = listOf(CatalogNoiseNode(5, 1, listOf(CatalogNoiseNode(7, 7), CatalogNoiseNode(4, 4), CatalogNoiseNode(8, 5), CatalogNoiseNode(3, 6))), CatalogNoiseNode(10, 11, listOf(CatalogNoiseNode(11, 12), CatalogNoiseNode(12, 13), CatalogNoiseNode(13, 14))), CatalogNoiseNode(1, 0, listOf(CatalogNoiseNode(1, 3))), CatalogNoiseNode(2, 2, listOf(CatalogNoiseNode(2, 8)))),
    equalizer = listOf(CatalogEqualizer(11, 0, 0, 0, -1), CatalogEqualizer(13, 1, 0, 0, -1), CatalogEqualizer(14, 2, 0, 0, -1), CatalogEqualizer(12, 3, 0, 0, -1), CatalogEqualizer(30, 7, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = listOf(3, 0),
    flags = mapOf("equalizer" to 4, "customEqualizer" to 1, "customEqUiVersion" to 2, "gameMode" to 1, "wearDetection" to 2, "multiDevicesConnect" to 2, "sleepDetection" to 1, "swiftPair" to 1, "voiceCommand" to 2, "headMotion" to 1, "highToneQuality" to 1, "spatialHiResMutex" to 1, "bassEngineSupport" to 1, "promptVolume" to 1, "heyFindDevice" to 1, "fitDetection" to 1, "utcTimeZone" to 1, "sendHostCapabilities" to 1, "zenMode" to 3, "longPressType" to 8833, "supportPinch" to 1, "noiseReductionUIVersion" to 2, "spatialDescriptionType" to 1, "incomingCallControl" to 0, "hearingEnhancement" to 1, "headSetSoundRecord" to 1, "controlAutoVolumeSupport" to 1, "collectLogs" to 1, "spineHealth" to 2, "speechPerception" to 1, "gmnVoiceAssist" to 1),
    lists = mapOf("spatialTypes" to listOf(0, 1, 2), "customEqFrequency" to listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000), "gameSoundMutexes" to listOf(1, 3)),
)
