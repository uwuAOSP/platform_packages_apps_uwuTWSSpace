/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel
import org.uwuaosp.twsspace.protocol.oplus.CatalogNoiseNode

// OPPO Enco Air4 Pro. Protocol data from the EncoDeck OppoCatalog.
internal val model067C10 = CatalogModel(
    productId = "067C10",
    brand = "oppo",
    form = "T1",
    names = listOf("OPPO Enco Air4 Pro"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = listOf(CatalogNoiseNode(5, 1, listOf(CatalogNoiseNode(7, 7), CatalogNoiseNode(4, 4), CatalogNoiseNode(8, 5), CatalogNoiseNode(3, 6))), CatalogNoiseNode(1, 0, listOf(CatalogNoiseNode(1, 3))), CatalogNoiseNode(2, 2, listOf(CatalogNoiseNode(2, 8)))),
    equalizer = listOf(CatalogEqualizer(1, 0, 0, 0, -1), CatalogEqualizer(2, 1, 0, 0, -1), CatalogEqualizer(3, 2, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 2, "gameMode" to 1, "wearDetection" to 1, "multiDevicesConnect" to 1, "highToneQuality" to 1, "heyFindDevice" to 1, "fitDetection" to 1, "spatialDescriptionType" to 2, "hearingEnhancement" to 1, "personalNoise" to 1, "personalNoiseCompat" to 1),
    lists = mapOf("spatialTypes" to listOf(0, 1)),
)
