/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: GPL-3.0-only
 */

package org.uwuaosp.twsspace.protocol.moondrop

internal data class GaiaFeatures(val versions: Map<Int, Int>, val more: Boolean) {
    companion object {
        fun decode(payload: ByteArray): GaiaFeatures? {
            if (payload.isEmpty()) return null
            val prefix = payload.size % 2
            if (prefix == 1 && payload[0].toInt() !in 0..1) return null
            val versions = linkedMapOf<Int, Int>()
            for (i in prefix until payload.size step 2) {
                val feature = payload[i].toInt() and 0xFF
                val version = payload[i + 1].toInt() and 0xFF
                if (feature > 127 || version == 0 || versions.put(feature, version) != null) return null
            }
            return GaiaFeatures(versions, prefix == 1 && payload[0] == 1.toByte())
        }
    }
}
