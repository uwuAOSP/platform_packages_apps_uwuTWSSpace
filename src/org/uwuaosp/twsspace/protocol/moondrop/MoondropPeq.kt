/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: GPL-3.0-only
 */

package org.uwuaosp.twsspace.protocol.moondrop

import org.uwuaosp.twsspace.model.CustomEqualizer
import org.uwuaosp.twsspace.model.EqualizerBand
import kotlin.math.roundToInt

/** Preserve frequency, Q, filter and pre-gain; edit only gain fields from a fresh full read. */
internal class MoondropPeq private constructor(private val bytes: ByteArray) {
    val bandCount = (bytes.size - 4) / 7
    val state: CustomEqualizer
        get() {
            val bands = (0 until bandCount).map { i ->
                val offset = 4 + i * 7
                EqualizerBand(u16(offset), (s16(offset + 5) / 6.0).roundToInt())
            }
            return CustomEqualizer(bands, -120, 30)
        }

    fun withGains(gainsTenths: List<Int>): ByteArray? {
        if (gainsTenths.size != bandCount) return null
        val result = bytes.copyOf()
        gainsTenths.forEachIndexed { i, gain ->
            val offset = 4 + i * 7 + 5
            if (gain != state.bands[i].gainTenths) {
                if (gain !in -120..30) return null
                result[offset] = (gain * 6 shr 8).toByte()
                result[offset + 1] = (gain * 6).toByte()
            }
        }
        return result
    }

    fun encode() = bytes.copyOf()
    private fun u16(offset: Int) = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
    private fun s16(offset: Int) = u16(offset).toShort().toInt()

    companion object {
        fun decode(payload: ByteArray): MoondropPeq? {
            if (payload.size < 11 || (payload.size - 4) % 7 != 0) return null
            val count = (payload.size - 4) / 7
            if (count !in 1..10 || payload[0] != 0.toByte() || (payload[1].toInt() and 0xFF) != count - 1) return null
            val result = MoondropPeq(payload.copyOf())
            for (i in 0 until count) {
                val offset = 4 + i * 7
                if (result.u16(offset) !in 20..20000 || result.u16(offset + 2) !in 1..40960 || payload[offset + 4] != 0.toByte()) return null
                if (result.s16(offset + 5) !in -720..180) return null
            }
            return result
        }
    }
}
