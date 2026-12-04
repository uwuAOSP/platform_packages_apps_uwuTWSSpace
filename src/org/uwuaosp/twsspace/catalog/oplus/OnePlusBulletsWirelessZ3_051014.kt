/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel

// OnePlus Bullets Wireless Z3. Protocol data from the EncoDeck OppoCatalog.
internal val model051014 = CatalogModel(
    productId = "051014",
    brand = "OnePlus",
    form = "N",
    names = listOf("OnePlus Bullets Wireless Z3"),
    uuid = "00001107-D102-11E1-9B23-00025B00A5A5",
    noise = emptyList(),
    equalizer = listOf(CatalogEqualizer(11, 0, 0, 0, -1), CatalogEqualizer(14, 3, 0, 0, -1), CatalogEqualizer(12, 1, 0, 0, -1), CatalogEqualizer(13, 2, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 4, "customEqualizer" to 0, "customEqMax" to 3, "bassEngineSupport" to 1, "spatialDescriptionType" to 4),
    lists = mapOf("spatialTypes" to listOf(0, 1)),
)
