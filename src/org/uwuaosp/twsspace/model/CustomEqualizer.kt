/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.model

data class EqualizerBand(val frequencyHz: Int, val gainTenths: Int)

data class CustomEqualizer(
    val bands: List<EqualizerBand>,
    val minGainTenths: Int,
    val maxGainTenths: Int,
)
