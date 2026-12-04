/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel

// OPPO Enco R. Protocol data from the EncoDeck OppoCatalog.
internal val model063010 = CatalogModel(
    productId = "063010",
    brand = "oppo",
    form = "T2",
    names = listOf("OPPO Enco R"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = emptyList(),
    equalizer = listOf(CatalogEqualizer(1, 0, 0, 0, -1), CatalogEqualizer(2, 1, 0, 0, -1), CatalogEqualizer(3, 2, 0, 0, -1), CatalogEqualizer(4, 3, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 1, "gameMode" to 1),
    lists = emptyMap(),
)
