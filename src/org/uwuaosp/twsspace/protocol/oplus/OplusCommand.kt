/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol.oplus

import java.util.concurrent.atomic.AtomicInteger

internal object OplusCommand {
    // Queries (0x01xx)
    const val HANDSHAKE = 0x0100
    const val QUERY_PRODUCT_ID = 0x0103
    const val QUERY_FIRMWARE = 0x0105
    const val QUERY_BATTERY = 0x0106
    const val QUERY_NOISE_CONTROL = 0x010C
    const val QUERY_FEATURE_STATUS = 0x010D
    const val QUERY_EQUALIZER = 0x010F
    const val QUERY_BASS_ENGINE = 0x0124
    const val QUERY_SPATIAL_TYPE = 0x012A

    // Event subscription / notifications (0x02xx)
    const val DEVICE_EVENT = 0x0204
    const val SUBSCRIBE_EVENTS = 0x0205

    // Settings (0x04xx)
    const val FIND_EARBUDS = 0x0400
    const val SET_FEATURE = 0x0403
    const val SET_NOISE_CONTROL = 0x0404
    const val SET_EQUALIZER = 0x0406
    const val SET_HOST_CAPABILITIES = 0x0419
    const val SET_SPATIAL_AUDIO = 0x0422

    // Device-originated (0x05xx)
    const val TIME_REQUEST = 0x0500
    const val FEATURE_CHANGED_NOTIFICATION = 0x0503
    const val EQUALIZER_CHANGED_NOTIFICATION = 0x0504
    const val BASS_ENGINE_CHANGED_NOTIFICATION = 0x0508
    const val SPATIAL_AUDIO_NOTIFICATION = 0x0510

    const val RESPONSE_FLAG = 0x8000

    fun responseOf(request: Int): Int = request or RESPONSE_FLAG
}

internal object OplusEventCode {
    const val BATTERY = 0x01
    const val WEAR_STATE = 0x02
    const val NOISE_CONTROL = 0x03
}

internal class OplusSequenceAllocator {
    companion object {
        const val FIXED_QUERY: Byte = 0x00
        const val FIXED_SET: Byte = 0xF0.toByte()
        private const val FIRST = 0x01
        private const val LAST = 0xEF
    }

    private val nextSeq = AtomicInteger(FIRST)

    fun next(): Byte {
        while (true) {
            val current = nextSeq.get()
            val following = if (current >= LAST) FIRST else current + 1
            if (nextSeq.compareAndSet(current, following)) {
                return current.toByte()
            }
        }
    }
}
