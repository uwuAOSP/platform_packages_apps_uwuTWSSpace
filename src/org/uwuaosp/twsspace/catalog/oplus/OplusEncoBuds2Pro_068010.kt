/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel

// OPPO Enco Buds2 Pro. Protocol data from the EncoDeck OppoCatalog.
internal val model068010 = CatalogModel(
    productId = "068010",
    brand = "oppo",
    form = "T2",
    names = listOf("OPPO Enco Buds2 Pro"),
    uuid = "00001107-D102-11E1-9B23-00025B00A5A5",
    noise = emptyList(),
    equalizer = listOf(CatalogEqualizer(11, 0, 0, 0, -1), CatalogEqualizer(12, 2, 0, 0, -1), CatalogEqualizer(13, 1, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 2, "gameMode" to 1, "heyFindDevice" to 1),
    lists = emptyMap(),
)
