/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol.nicehck

/** Protocol facts from ZaeXT/NiceHCK_Controller (MIT). Length and opcode are little endian. */
internal data class NiceHckFrame(val opcode: Int, val payload: ByteArray = byteArrayOf()) {
    fun encode(): ByteArray {
        require(opcode in 0..65535 && payload.size <= 256)
        val length = payload.size + 3
        return byteArrayOf(
            0x4E, length.toByte(), (length ushr 8).toByte(), 0,
            opcode.toByte(), (opcode ushr 8).toByte(),
        ) + payload
    }
}

internal class NiceHckFrameDecoder {
    private var buffer = byteArrayOf()

    fun push(bytes: ByteArray, count: Int): List<NiceHckFrame> {
        buffer += bytes.copyOf(count)
        val frames = mutableListOf<NiceHckFrame>()
        var offset = 0
        while (buffer.size - offset >= 6) {
            val length = (buffer[offset + 1].toInt() and 0xFF) or
                ((buffer[offset + 2].toInt() and 0xFF) shl 8)
            if (buffer[offset] != 0x4E.toByte() || length !in 3..259 || buffer[offset + 3] != 0.toByte()) {
                offset++
                continue
            }
            val end = offset + length + 3
            if (end > buffer.size) break
            val opcode = (buffer[offset + 4].toInt() and 0xFF) or
                ((buffer[offset + 5].toInt() and 0xFF) shl 8)
            frames += NiceHckFrame(opcode, buffer.copyOfRange(offset + 6, end))
            offset = end
        }
        buffer = buffer.copyOfRange(offset, buffer.size)
        return frames
    }
}
