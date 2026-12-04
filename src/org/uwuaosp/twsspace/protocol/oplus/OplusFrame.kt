/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol.oplus

import java.io.ByteArrayOutputStream

/**
 * Application-layer Oplus/HeyMelody packet carried inside one or more link frames.
 * Wire layout: CMD (u16 LE) | SEQ (u8) | PLEN (u16 LE) | payload
 */
internal data class OplusFrame(
    val command: Int,
    val sequence: Byte,
    val payload: ByteArray,
) {
    val isResponse: Boolean
        get() = (command and OplusCommand.RESPONSE_FLAG) != 0

    val baseCommand: Int
        get() = command and OplusCommand.RESPONSE_FLAG.inv()

    fun encodePacket(): ByteArray {
        require(payload.size <= MAX_PAYLOAD_LENGTH) {
            "Payload too large: ${payload.size}"
        }
        val out = ByteArray(PACKET_HEADER_LENGTH + payload.size)
        out[0] = (command and 0xFF).toByte()
        out[1] = ((command ushr 8) and 0xFF).toByte()
        out[2] = sequence
        out[3] = (payload.size and 0xFF).toByte()
        out[4] = ((payload.size ushr 8) and 0xFF).toByte()
        payload.copyInto(out, PACKET_HEADER_LENGTH)
        return out
    }

    fun encodeLinkFrames(): List<ByteArray> = OplusLink.encode(encodePacket())

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OplusFrame) return false
        return command == other.command &&
            sequence == other.sequence &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = command
        result = 31 * result + sequence
        result = 31 * result + payload.contentHashCode()
        return result
    }

    companion object {
        const val MAGIC: Byte = 0xAA.toByte()
        const val PACKET_HEADER_LENGTH = 5
        const val MAX_LINK_FRAME_LENGTH = 660
        const val MAX_PAYLOAD_LENGTH = 16 * 1024

        fun tryParsePacket(packet: ByteArray, offset: Int = 0, length: Int = packet.size - offset): OplusFrame? {
            if (length < PACKET_HEADER_LENGTH) return null
            val cmd = (packet[offset].toInt() and 0xFF) or
                ((packet[offset + 1].toInt() and 0xFF) shl 8)
            val seq = packet[offset + 2]
            val plen = (packet[offset + 3].toInt() and 0xFF) or
                ((packet[offset + 4].toInt() and 0xFF) shl 8)
            if (plen != length - PACKET_HEADER_LENGTH) return null
            val payload = packet.copyOfRange(offset + PACKET_HEADER_LENGTH, offset + length)
            return OplusFrame(cmd, seq, payload)
        }
    }
}

internal object OplusLink {
    const val CTRL_SINGLE: Byte = 0
    const val CTRL_FIRST: Byte = 1
    const val CTRL_MIDDLE: Byte = 2
    const val CTRL_LAST: Byte = 3

    private fun varintLength(value: Int): Int = if (value < 0x80) 1 else 2

    fun encode(packet: ByteArray): List<ByteArray> {
        val singleLen = 2 + packet.size
        if (1 + varintLength(singleLen) + singleLen <= OplusFrame.MAX_LINK_FRAME_LENGTH) {
            return listOf(build(CTRL_SINGLE, null, packet, 0, packet.size))
        }
        val maxChunk = OplusFrame.MAX_LINK_FRAME_LENGTH - 1 - 2 - 3
        val frames = mutableListOf<ByteArray>()
        var offset = 0
        var fsn = 0
        while (offset < packet.size) {
            val size = minOf(maxChunk, packet.size - offset)
            val ctrl = when {
                offset == 0 -> CTRL_FIRST
                offset + size >= packet.size -> CTRL_LAST
                else -> CTRL_MIDDLE
            }
            frames += build(ctrl, (fsn++ and 0xFF).toByte(), packet, offset, size)
            offset += size
        }
        return frames
    }

    private fun build(ctrl: Byte, fsn: Byte?, src: ByteArray, offset: Int, length: Int): ByteArray {
        val len = 2 + (if (fsn != null) 1 else 0) + length
        val vLen = varintLength(len)
        val out = ByteArray(1 + vLen + len)
        out[0] = OplusFrame.MAGIC
        if (vLen == 1) {
            out[1] = len.toByte()
        } else {
            out[1] = ((len and 0x7F) or 0x80).toByte()
            out[2] = (len ushr 7).toByte()
        }
        var p = 1 + vLen
        out[p++] = ctrl
        out[p++] = 0x00
        if (fsn != null) out[p++] = fsn
        src.copyInto(out, p, offset, offset + length)
        return out
    }
}

/**
 * Incremental stream de-framer for RFCOMM byte streams.
 * Handles split packets, sticky packets, and multi-frame fragment reassembly.
 */
internal class OplusFrameDecoder {
    private val buffer = ByteArray(MAX_ACCEPTED_LEN * 4)
    private var count = 0
    private val reassembly = ByteArrayOutputStream()
    private var nextFsn = -1

    fun push(data: ByteArray, length: Int = data.size): List<OplusFrame> {
        val frames = mutableListOf<OplusFrame>()
        var pos = 0
        while (pos < length) {
            val take = minOf(length - pos, buffer.size - count)
            data.copyInto(buffer, count, pos, pos + take)
            count += take
            pos += take
            drain(frames)
        }
        return frames
    }

    fun reset() {
        count = 0
        reassembly.reset()
        nextFsn = -1
    }

    private fun drain(frames: MutableList<OplusFrame>) {
        var offset = 0
        while (offset < count) {
            val magicIdx = findMagic(offset)
            if (magicIdx < 0) {
                offset = count
                break
            }
            offset = magicIdx
            val available = count - offset
            if (available < 4) break

            val b1 = buffer[offset + 1].toInt() and 0xFF
            val len: Int
            val headerBytes: Int
            if ((b1 and 0x80) == 0) {
                len = b1
                headerBytes = 2
            } else {
                if (available < 5) break
                val b2 = buffer[offset + 2].toInt() and 0xFF
                len = (b1 and 0x7F) or (b2 shl 7)
                headerBytes = 3
            }

            if (len < 2 || len > MAX_ACCEPTED_LEN) {
                offset++
                continue
            }
            val totalFrameBytes = headerBytes + len
            if (available < totalFrameBytes) break

            val ctrlByte = buffer[offset + headerBytes]
            val zeroByte = buffer[offset + headerBytes + 1]
            val ctrl = (ctrlByte.toInt() and 0x03).toByte()
            if (zeroByte != 0.toByte()) {
                offset++
                continue
            }

            if (ctrl == OplusLink.CTRL_SINGLE) {
                val chunkOffset = offset + headerBytes + 2
                val chunkLen = len - 2
                val parsed = OplusFrame.tryParsePacket(buffer, chunkOffset, chunkLen)
                if (parsed != null) {
                    frames += parsed
                    offset += totalFrameBytes
                } else {
                    offset++
                }
            } else {
                if (len < 3) {
                    offset++
                    continue
                }
                val fsn = buffer[offset + headerBytes + 2].toInt() and 0xFF
                val chunkOffset = offset + headerBytes + 3
                val chunkLen = len - 3
                acceptFragment(ctrl, fsn, chunkOffset, chunkLen, frames)
                offset += totalFrameBytes
            }
        }

        if (offset > 0) {
            val remaining = count - offset
            if (remaining > 0) {
                buffer.copyInto(buffer, 0, offset, count)
            }
            count = remaining
        }
    }

    private fun findMagic(start: Int): Int {
        for (i in start until count) {
            if (buffer[i] == OplusFrame.MAGIC) return i
        }
        return -1
    }

    private fun acceptFragment(
        ctrl: Byte,
        fsn: Int,
        chunkOffset: Int,
        chunkLen: Int,
        frames: MutableList<OplusFrame>,
    ) {
        when (ctrl) {
            OplusLink.CTRL_FIRST -> {
                reassembly.reset()
                reassembly.write(buffer, chunkOffset, chunkLen)
                nextFsn = (fsn + 1) and 0xFF
            }
            OplusLink.CTRL_MIDDLE, OplusLink.CTRL_LAST -> {
                if (nextFsn != fsn) {
                    reassembly.reset()
                    nextFsn = -1
                    return
                }
                reassembly.write(buffer, chunkOffset, chunkLen)
                if (ctrl == OplusLink.CTRL_LAST) {
                    val packet = reassembly.toByteArray()
                    reassembly.reset()
                    nextFsn = -1
                    OplusFrame.tryParsePacket(packet)?.let { frames += it }
                } else {
                    nextFsn = (fsn + 1) and 0xFF
                }
            }
        }
    }

    companion object {
        private const val MAX_ACCEPTED_LEN = 1024
    }
}
