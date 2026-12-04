/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogEqualizer
import org.uwuaosp.twsspace.protocol.oplus.CatalogModel

// OnePlus Open Buds. Protocol data from the EncoDeck OppoCatalog.
internal val model065C14 = CatalogModel(
    productId = "065C14",
    brand = "OnePlus",
    form = "O1",
    names = listOf("OnePlus Open Buds"),
    uuid = "0000079A-D102-11E1-9B23-00025B00A5A5",
    noise = emptyList(),
    equalizer = listOf(CatalogEqualizer(35, 0, 0, 0, -1), CatalogEqualizer(34, 1, 0, 0, -1), CatalogEqualizer(28, 2, 0, 0, -1)),
    equalizerCompat = emptyList(),
    equalizerByVersion = listOf(CatalogEqualizer(12, 3, 4, 0, -1)),
    gameSoundTypes = emptyList(),
    flags = mapOf("equalizer" to 4, "gameMode" to 1, "wearDetection" to 1, "multiDevicesConnect" to 1, "promptVolume" to 1, "heyFindDevice" to 1, "spatialDescriptionType" to 4, "longPressVolume" to 1, "tapLevelSetting" to 1, "controlAutoVolumeSupport" to 1),
    lists = mapOf("spatialTypes" to listOf(0, 1)),
)
