/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol.oplus

import org.uwuaosp.twsspace.model.BatteryReading
import org.uwuaosp.twsspace.model.BatteryState
import org.uwuaosp.twsspace.model.SpatialAudioMode

internal data class OplusFeatureValue(val featureId: Int, val value: Int)

internal data class OplusNoiseReport(val subtype: Int, val type: Int, val bitmap: Int)

internal object OplusParsers {
    const val STATUS_OK = 0x00

    fun isAckOk(frame: OplusFrame, expectedBaseCommand: Int): Boolean {
        return frame.command == OplusCommand.responseOf(expectedBaseCommand) &&
            frame.payload.isNotEmpty() &&
            (frame.payload[0].toInt() and 0xFF) == STATUS_OK
    }

    fun parseProductId(frame: OplusFrame): Int? {
        val p = frame.payload
        if (frame.command != OplusCommand.responseOf(OplusCommand.QUERY_PRODUCT_ID) ||
            p.size < 4 ||
            (p[0].toInt() and 0xFF) != STATUS_OK
        ) {
            return null
        }
        return (p[1].toInt() and 0xFF) or
            ((p[2].toInt() and 0xFF) shl 8) or
            ((p[3].toInt() and 0xFF) shl 16)
    }

    fun parseVersions(frame: OplusFrame): String? {
        val p = frame.payload
        if (frame.command != OplusCommand.responseOf(OplusCommand.QUERY_FIRMWARE) ||
            p.size < 3 ||
            (p[0].toInt() and 0xFF) != STATUS_OK
        ) {
            return null
        }
        val text = p.copyOfRange(2, p.size).toString(Charsets.UTF_8)
        val parts = text.split(',').map { it.trim() }
        // Triples: component, type, version. Prefer left/main bud version.
        val versions = mutableListOf<Pair<Int, String>>()
        var i = 0
        while (i + 2 < parts.size) {
            val comp = parts[i].toIntOrNull()
            val ver = parts[i + 2]
            if (comp != null && ver.isNotBlank()) {
                versions += comp to ver
            }
            i += 3
        }
        return versions.firstOrNull { it.first == 1 }?.second
            ?: versions.firstOrNull()?.second
    }

    fun parseBattery(frame: OplusFrame): BatteryState? {
        val p = frame.payload
        val isResponse = frame.command == OplusCommand.responseOf(OplusCommand.QUERY_BATTERY)
        val isEvent = frame.command == OplusCommand.DEVICE_EVENT &&
            p.isNotEmpty() &&
            (p[0].toInt() and 0xFF) == OplusEventCode.BATTERY
        if (!isResponse && !isEvent) return null
        if (p.size < 2 || (isResponse && (p[0].toInt() and 0xFF) != STATUS_OK)) return null

        val count = p[1].toInt() and 0xFF
        if (p.size < 2 + count * 2) return null

        var left: BatteryReading? = null
        var right: BatteryReading? = null
        var case: BatteryReading? = null
        var main: BatteryReading? = null

        for (i in 0 until count) {
            val comp = p[2 + i * 2].toInt() and 0xFF
            val raw = p[3 + i * 2].toInt() and 0xFF
            val level = raw and 0x7F
            if (level > 100) continue
            val reading = BatteryReading(level, (raw and 0x80) != 0)
            when (comp) {
                1 -> left = reading
                2 -> right = reading
                3 -> case = reading
                0, 4 -> main = reading
            }
        }
        val state = BatteryState(left = left, right = right, case = case, main = main)
        return if (state.hasAny) state else null
    }

    fun parseNoiseReport(frame: OplusFrame): OplusNoiseReport? {
        val p = frame.payload
        val bodyOffset: Int
        if (frame.command == OplusCommand.responseOf(OplusCommand.QUERY_NOISE_CONTROL)) {
            if (p.isEmpty() || (p[0].toInt() and 0xFF) != STATUS_OK) return null
            bodyOffset = 1
        } else if (frame.command == OplusCommand.DEVICE_EVENT &&
            p.isNotEmpty() &&
            (p[0].toInt() and 0xFF) == OplusEventCode.NOISE_CONTROL
        ) {
            bodyOffset = 1
        } else {
            return null
        }

        if (p.size - bodyOffset < 3) return null
        val subtype = p[bodyOffset].toInt() and 0xFF
        val type = p[bodyOffset + 1].toInt() and 0xFF
        val bitCount = minOf(4, p.size - (bodyOffset + 2))
        var bitmap = 0
        for (i in 0 until bitCount) {
            bitmap = bitmap or ((p[bodyOffset + 2 + i].toInt() and 0xFF) shl (8 * i))
        }
        return OplusNoiseReport(subtype, type, bitmap)
    }

    fun parseFeatureStatus(frame: OplusFrame): List<OplusFeatureValue>? {
        val p = frame.payload
        val isResponse = frame.command == OplusCommand.responseOf(OplusCommand.QUERY_FEATURE_STATUS)
        val isNotify = frame.command == OplusCommand.FEATURE_CHANGED_NOTIFICATION
        if (!isResponse && !isNotify) return null
        if (isResponse) {
            if (p.size < 2 || (p[0].toInt() and 0xFF) != STATUS_OK) return null
            val count = p[1].toInt() and 0xFF
            if (p.size < 2 + count * 2) return null
            return List(count) { i ->
                OplusFeatureValue(
                    featureId = p[2 + i * 2].toInt() and 0xFF,
                    value = p[3 + i * 2].toInt() and 0xFF,
                )
            }
        } else {
            // Notification: [count]([feature][value])*count or [feature][value]
            if (p.size == 2) {
                return listOf(OplusFeatureValue(p[0].toInt() and 0xFF, p[1].toInt() and 0xFF))
            }
            if (p.size >= 3) {
                val count = p[0].toInt() and 0xFF
                if (p.size >= 1 + count * 2) {
                    return List(count) { i ->
                        OplusFeatureValue(
                            featureId = p[1 + i * 2].toInt() and 0xFF,
                            value = p[2 + i * 2].toInt() and 0xFF,
                        )
                    }
                }
            }
            return null
        }
    }

    fun parseEqualizer(frame: OplusFrame): Int? {
        val p = frame.payload
        if (frame.command == OplusCommand.responseOf(OplusCommand.QUERY_EQUALIZER)) {
            if (p.size < 2 || (p[0].toInt() and 0xFF) != STATUS_OK) return null
            return p[1].toInt() and 0xFF
        }
        if (frame.command == OplusCommand.EQUALIZER_CHANGED_NOTIFICATION && p.isNotEmpty()) {
            return p[0].toInt() and 0xFF
        }
        return null
    }

    fun parseSpatialType(frame: OplusFrame): SpatialAudioMode? {
        val p = frame.payload
        if (frame.command == OplusCommand.responseOf(OplusCommand.QUERY_SPATIAL_TYPE)) {
            if (p.size < 2 || (p[0].toInt() and 0xFF) != STATUS_OK) return null
            val v = p[1].toInt() and 0xFF
            return if (v <= 2) SpatialAudioMode.fromWire(v) else null
        }
        if (frame.command == OplusCommand.SPATIAL_AUDIO_NOTIFICATION && p.isNotEmpty()) {
            val v = p[0].toInt() and 0xFF
            return if (v <= 2) SpatialAudioMode.fromWire(v) else null
        }
        return null
    }
}
