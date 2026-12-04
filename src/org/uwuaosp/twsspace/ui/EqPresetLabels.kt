/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.uwuaosp.twsspace.model.EqPreset

internal fun EqPreset.label(context: Context): String = context.getString(titleRes, modeType)

@Composable
internal fun EqPreset.label(): String = stringResource(titleRes, modeType)
