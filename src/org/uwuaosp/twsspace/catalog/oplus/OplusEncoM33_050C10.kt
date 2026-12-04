/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel
import org.uwuaosp.twsspace.protocol.oplus.CatalogNoiseNode

// OPPO Enco M33. Protocol data from the EncoDeck OppoCatalog.
internal val model050C10 = CatalogModel(
    productId = "050C10",
    brand = "oppo",
    form = "N",
    names = listOf("OPPO Enco M33"),
    uuid = "00001107-D102-11E1-9B23-00025B00A5A5",
    noise = listOf(CatalogNoiseNode(5, 0), CatalogNoiseNode(1, 1), CatalogNoiseNode(2, 2)),
    equalizer = listOf(CatalogEqualizer(1, 0, 0, 0, -1), CatalogEqualizer(13, 2, 0, 0, -1), CatalogEqualizer(3, 3, 0, 0, -1), CatalogEqualizer(2, 1, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 2, "bassEngineSupport" to 1, "heyFindDevice" to 1, "fitDetection" to 1),
    lists = emptyMap(),
)
