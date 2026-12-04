/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel

// OPPO Enco Buds3s. Protocol data from the EncoDeck OppoCatalog.
internal val model06F450 = CatalogModel(
    productId = "06F450",
    brand = "oppo",
    form = "T2",
    names = listOf("OPPO Enco Buds3s"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = emptyList(),
    equalizer = listOf(CatalogEqualizer(26, 0, 0, 0, -1), CatalogEqualizer(28, 2, 0, 0, -1), CatalogEqualizer(29, 1, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 4, "customEqualizer" to 1, "gameMode" to 1, "multiDevicesConnect" to 1, "promptVolume" to 1, "heyFindDevice" to 1, "spatialDescriptionType" to 2, "collectLogs" to 1),
    lists = mapOf("spatialTypes" to listOf(0, 1), "gameSoundMutexes" to listOf(1)),
)
