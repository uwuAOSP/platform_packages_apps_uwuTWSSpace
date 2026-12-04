/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel

// OnePlus Nord Buds 2r. Protocol data from the EncoDeck OppoCatalog.
internal val model062C14 = CatalogModel(
    productId = "062C14",
    brand = "OnePlus",
    form = "T2",
    names = listOf("OnePlus Nord Buds 2r"),
    uuid = "00001107-D102-11E1-9B23-00025B00A5A5",
    noise = emptyList(),
    equalizer = listOf(CatalogEqualizer(11, 0, 0, 0, -1), CatalogEqualizer(12, 2, 0, 0, -1), CatalogEqualizer(13, 1, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 4, "customEqualizer" to 1, "gameMode" to 1, "heyFindDevice" to 1),
    lists = emptyMap(),
)
