/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel
import org.uwuaosp.twsspace.protocol.oplus.CatalogNoiseNode

// OPPO Enco X. Protocol data from the EncoDeck OppoCatalog.
internal val model061410 = CatalogModel(
    productId = "061410",
    brand = "oppo",
    form = "T1",
    names = listOf("OPPO Enco X"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = listOf(CatalogNoiseNode(4, 3), CatalogNoiseNode(3, 2), CatalogNoiseNode(1, 0), CatalogNoiseNode(2, 1)),
    equalizer = listOf(CatalogEqualizer(5, 0, 0, 0, -1), CatalogEqualizer(6, 1, 0, 0, -1), CatalogEqualizer(7, 2, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 1, "wearDetection" to 1, "highToneQuality" to 1, "heyFindDevice" to 1, "fitDetection" to 1, "hearingEnhancementNew" to 1),
    lists = emptyMap(),
)
