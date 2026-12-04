/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.catalog.oplus

import org.uwuaosp.twsspace.protocol.oplus.CatalogModel

// OPPO Enco W51. Protocol data from the EncoDeck OppoCatalog.
internal val model060C10 = CatalogModel(
    productId = "060C10",
    brand = "oppo",
    form = "T1",
    names = listOf("OPPO Enco W51"),
    uuid = "00001107-D102-11E1-9B23-00025B00A5A5",
    noise = emptyList(),
    equalizer = emptyList(),
    equalizerCompat = emptyList(),
    equalizerByVersion = emptyList(),
    gameSoundTypes = emptyList(),
    flags = mapOf("wearDetection" to 1, "heyFindDevice" to 1),
    lists = emptyMap(),
)
