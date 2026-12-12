/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol.oplus

import org.uwuaosp.twsspace.model.SpatialAudioMode

internal object OplusFeatureIds {
    const val IN_EAR_DETECTION = 0x04
    const val GAMING_MODE = 0x06
    const val GAMING_MASTER = 0x28
    const val DUAL_CONNECTION = 0x11
    const val BASS_ENGINE = 0x1D
    const val SPATIAL_V1 = 0x1B
}

internal fun oplusSpatialMode(value: Int): SpatialAudioMode? = when (value) {
    0 -> SpatialAudioMode.OFF
    1 -> SpatialAudioMode.FIXED
    2 -> SpatialAudioMode.HEAD_TRACKING
    else -> null
}

internal val SpatialAudioMode.oplusValue: Int
    get() = when (this) {
        SpatialAudioMode.OFF -> 0
        SpatialAudioMode.FIXED -> 1
        SpatialAudioMode.HEAD_TRACKING -> 2
    }
