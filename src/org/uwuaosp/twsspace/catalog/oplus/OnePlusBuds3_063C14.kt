/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel
import org.uwuaosp.twsspace.protocol.oplus.CatalogNoiseNode

// OnePlus Buds 3. Protocol data from the EncoDeck OppoCatalog.
internal val model063C14 = CatalogModel(
    productId = "063C14",
    brand = "OnePlus",
    form = "T1",
    names = listOf("OnePlus Buds 3"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = listOf(CatalogNoiseNode(5, 1, listOf(CatalogNoiseNode(7, 7), CatalogNoiseNode(4, 4), CatalogNoiseNode(8, 5), CatalogNoiseNode(3, 6))), CatalogNoiseNode(1, 0, listOf(CatalogNoiseNode(1, 3))), CatalogNoiseNode(2, 2, listOf(CatalogNoiseNode(2, 8)))),
    equalizer = listOf(CatalogEqualizer(11, 0, 0, 0, -1), CatalogEqualizer(14, 2, 0, 0, -1), CatalogEqualizer(12, 1, 0, 0, -1)),
    equalizerCompat = listOf(CatalogEqualizer(13, 3, 4, 119, -1)),
    equalizerByVersion = emptyList(),
    gameSoundTypes = listOf(1, 0),
    flags = mapOf("equalizer" to 4, "customEqualizer" to 1, "gameMode" to 1, "wearDetection" to 1, "multiDevicesConnect" to 1, "highToneQuality" to 1, "bassEngineSupport" to 1, "heyFindDevice" to 1, "fitDetection" to 1, "spatialDescriptionType" to 4, "hearingEnhancement" to 1, "headSetSoundRecord" to 0, "controlAutoVolumeSupport" to 1),
    lists = mapOf("spatialTypes" to listOf(0, 1), "gameSoundMutexes" to listOf(1, 2, 3)),
)
