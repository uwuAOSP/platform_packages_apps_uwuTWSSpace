/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel

// OPPO Enco Air3. Protocol data from the EncoDeck OppoCatalog.
internal val model064C10 = CatalogModel(
    productId = "064C10",
    brand = "oppo",
    form = "T2",
    names = listOf("OPPO Enco Air3"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = emptyList(),
    equalizer = listOf(CatalogEqualizer(1, 0, 0, 0, -1), CatalogEqualizer(2, 1, 0, 0, -1), CatalogEqualizer(3, 2, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 2, "gameMode" to 1, "multiDevicesConnect" to 1, "heyFindDevice" to 1, "spatialDescriptionType" to 2),
    lists = mapOf("spatialTypes" to listOf(0, 1)),
)
