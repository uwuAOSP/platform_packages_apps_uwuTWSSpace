/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel

// OnePlus Nord Buds CE. Protocol data from the EncoDeck OppoCatalog.
internal val model061C14 = CatalogModel(
    productId = "061C14",
    brand = "OnePlus",
    form = "T2",
    names = listOf("OnePlus Nord Buds CE"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = emptyList(),
    equalizer = listOf(CatalogEqualizer(12, 1, 0, 0, -1), CatalogEqualizer(17, 0, 0, 0, -1), CatalogEqualizer(14, 2, 0, 0, -1), CatalogEqualizer(15, 3, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 4, "gameMode" to 1),
    lists = emptyMap(),
)
