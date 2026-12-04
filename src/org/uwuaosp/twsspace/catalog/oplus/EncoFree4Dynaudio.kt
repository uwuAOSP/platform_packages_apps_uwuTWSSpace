/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel
import org.uwuaosp.twsspace.protocol.oplus.CatalogNoiseNode

// OPPO Enco Free4 Dynaudio Edition (ETED1). Protocol data from the EncoDeck OppoCatalog.
internal val encoFree4Dynaudio = CatalogModel(
    productId = "06C010",
    brand = "oppo",
    form = "T1",
    names = listOf("OPPO Enco Free4（丹拿版）"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = listOf(
        CatalogNoiseNode(5, 1, listOf(
            CatalogNoiseNode(4, 4), CatalogNoiseNode(8, 5),
            CatalogNoiseNode(3, 6), CatalogNoiseNode(7, 7),
        )),
        CatalogNoiseNode(10, 11),
        CatalogNoiseNode(2, 2, listOf(CatalogNoiseNode(2, 8))),
        CatalogNoiseNode(1, 0, listOf(CatalogNoiseNode(1, 3))),
    ),
    equalizer = listOf(
        CatalogEqualizer(26, 0, 1, 0, -1),
        CatalogEqualizer(28, 1, 2, 0, -1),
        CatalogEqualizer(29, 2, 3, 0, -1),
        CatalogEqualizer(30, 3, 5, 0, -1),
    ),
    equalizerCompat = listOf(CatalogEqualizer(34, 7, 4, 118, -1)),
    equalizerByVersion = listOf(CatalogEqualizer(40, 8, 6, 136, -1)),
    flags = mapOf(
        "equalizer" to 4, "customEqualizer" to 1, "gameMode" to 1, "wearDetection" to 1,
        "multiDevicesConnect" to 1, "highToneQuality" to 1, "spatialHiResMutex" to 1,
        "promptVolume" to 1, "heyFindDevice" to 1, "fitDetection" to 1,
        "noiseReductionUIVersion" to 2, "spatialDescriptionType" to 2,
        "hearingEnhancement" to 1, "headSetSoundRecord" to 0, "controlAutoVolumeSupport" to 1,
    ),
    lists = mapOf("spatialTypes" to listOf(0, 1)),
)
