/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel
import org.uwuaosp.twsspace.protocol.oplus.CatalogNoiseNode

// OnePlus Buds Ace. Protocol data from the EncoDeck OppoCatalog.
internal val model062814 = CatalogModel(
    productId = "062814",
    brand = "OnePlus",
    form = "T1",
    names = listOf("OnePlus Buds Ace"),
    uuid = "00001107-D102-11E1-9B23-00025B00A5A5",
    noise = listOf(CatalogNoiseNode(5, 0), CatalogNoiseNode(1, 1), CatalogNoiseNode(2, 2)),
    equalizer = listOf(CatalogEqualizer(11, 0, 0, 0, -1), CatalogEqualizer(13, 2, 0, 0, -1), CatalogEqualizer(12, 1, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 4, "customEqualizer" to 1, "customEqMax" to 2, "gameMode" to 1, "bassEngineSupport" to 1, "heyFindDevice" to 1),
    lists = emptyMap(),
)
