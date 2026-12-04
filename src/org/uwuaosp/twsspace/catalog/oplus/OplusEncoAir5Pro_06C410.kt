/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel
import org.uwuaosp.twsspace.protocol.oplus.CatalogNoiseNode

// OPPO Enco Air5 Pro. Protocol data from the EncoDeck OppoCatalog.
internal val model06C410 = CatalogModel(
    productId = "06C410",
    brand = "oppo",
    form = "T1",
    names = listOf("OPPO Enco Air5 Pro", "OPPO Enco Einstein 1", "OPPO Enco Einstein 3"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = listOf(CatalogNoiseNode(5, 1, listOf(CatalogNoiseNode(7, 7), CatalogNoiseNode(4, 4), CatalogNoiseNode(8, 5), CatalogNoiseNode(3, 6))), CatalogNoiseNode(1, 0, listOf(CatalogNoiseNode(1, 3))), CatalogNoiseNode(2, 2, listOf(CatalogNoiseNode(2, 8)))),
    equalizer = listOf(CatalogEqualizer(26, 0, 0, 0, -1), CatalogEqualizer(28, 2, 0, 0, -1), CatalogEqualizer(29, 1, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = listOf(3, 0),
    flags = mapOf("equalizer" to 4, "customEqualizer" to 1, "customEqUiVersion" to 2, "gameMode" to 1, "wearDetection" to 1, "multiDevicesConnect" to 2, "swiftPair" to 1, "highToneQuality" to 1, "spatialHiResMutex" to 1, "bassEngineSupport" to 1, "promptVolume" to 1, "promptVolumePercent" to 1, "findDevice" to 1, "fitDetection" to 1, "longPressType" to 8833, "spatialDescriptionType" to 2, "hearingEnhancement" to 1, "collectLogs" to 1),
    lists = mapOf("spatialTypes" to listOf(0, 1), "customEqFrequency" to listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000), "gameSoundMutexes" to listOf(1, 2)),
)
