/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel
import org.uwuaosp.twsspace.protocol.oplus.CatalogNoiseNode

// OnePlus Buds Pro. Protocol data from the EncoDeck OppoCatalog.
internal val model060C14 = CatalogModel(
    productId = "060C14",
    brand = "OnePlus",
    form = "T1",
    names = listOf("OnePlus Buds Pro"),
    uuid = "00001107-D102-11E1-9B23-00025B00A5A5",
    noise = listOf(CatalogNoiseNode(7, 4), CatalogNoiseNode(4, 3), CatalogNoiseNode(3, 2), CatalogNoiseNode(1, 0), CatalogNoiseNode(2, 1)),
    equalizer = listOf(CatalogEqualizer(11, 0, 0, 0, -1), CatalogEqualizer(13, 3, 0, 0, -1), CatalogEqualizer(14, 2, 0, 0, -1), CatalogEqualizer(12, 1, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("customEqualizer" to 1, "wearDetection" to 1, "multiDevicesConnect" to 1, "heyFindDevice" to 1, "fitDetection" to 1, "zenMode" to 1, "hearingEnhancement" to 1, "opsReduction" to 1),
    lists = emptyMap(),
)
