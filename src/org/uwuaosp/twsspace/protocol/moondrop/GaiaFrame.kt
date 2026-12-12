/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: GPL-3.0-only
 */

package org.uwuaosp.twsspace.protocol.moondrop

/** GAIA QTiL protocol; see FEAKEuser/moondrop-control docs/PROTOCOL.md. */
internal data class GaiaFrame(
    val feature: Int,
    val command: Int,
    val payload: ByteArray = byteArrayOf(),
    val type: Int = 0,
) {
    fun encode(): ByteArray {
        require(feature in 0..127 && command in 0..127 && type in 0..3 && payload.size <= 255)
        val opcode = (feature shl 9) or (type shl 7) or command
        return byteArrayOf(
            0xFF.toByte(), 4, 0, payload.size.toByte(), 0, 0x1D,
            (opcode ushr 8).toByte(), opcode.toByte(),
        ) + payload
    }

    companion object {
        fun decodePdu(bytes: ByteArray): GaiaFrame? {
            if (bytes.size < 4 || bytes[0] != 0.toByte() || bytes[1] != 0x1D.toByte()) return null
            val opcode = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
            return GaiaFrame(opcode ushr 9, opcode and 0x7F, bytes.copyOfRange(4, bytes.size), (opcode ushr 7) and 3)
        }
    }
}

internal class GaiaFrameDecoder {
    private var buffer = byteArrayOf()

    fun push(bytes: ByteArray, count: Int): List<GaiaFrame> {
        buffer += bytes.copyOf(count)
        val frames = mutableListOf<GaiaFrame>()
        var offset = 0
        while (buffer.size - offset >= 4) {
            val version = buffer[offset + 1].toInt() and 0xFF
            val flags = buffer[offset + 2].toInt() and 0xFF
            if (buffer[offset] != 0xFF.toByte() || version !in listOf(1, 3, 4) || flags and 0xFC != 0) {
                offset++
                continue
            }
            val headerSize = if (version == 4 && flags and 2 != 0) 5 else 4
            if (buffer.size - offset < headerSize) break
            val length = if (headerSize == 5) {
                ((buffer[offset + 3].toInt() and 0xFF) shl 8) or (buffer[offset + 4].toInt() and 0xFF)
            } else buffer[offset + 3].toInt() and 0xFF
            if (length > 1024) {
                offset++
                continue
            }
            val end = offset + headerSize + 4 + length + (flags and 1)
            if (buffer.size < end) break
            var checksum = 0
            if (flags and 1 != 0) {
                for (i in offset until end) checksum = checksum xor (buffer[i].toInt() and 0xFF)
            }
            if (checksum == 0) {
                GaiaFrame.decodePdu(buffer.copyOfRange(offset + headerSize, offset + headerSize + 4 + length))
                    ?.let(frames::add)
            }
            offset = end
        }
        buffer = buffer.copyOfRange(offset, buffer.size)
        return frames
    }
}
