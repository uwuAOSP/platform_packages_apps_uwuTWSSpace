/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.uwuaosp.compose.widget.preference.PreferenceRow
import org.uwuaosp.compose.widget.preference.SettingsSection
import org.uwuaosp.twsspace.R
import org.uwuaosp.twsspace.bluetooth.TwsDeviceManager
import org.uwuaosp.twsspace.model.ConnectionState
import org.uwuaosp.twsspace.model.NoiseControlMode
import org.uwuaosp.twsspace.model.TwsDeviceState

/** Hosts an earbud setting picker above the original Bluetooth details page. */
class TwsOptionSheetActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val address = intent.getStringExtra(EXTRA_DEVICE_ADDRESS)
        val sheet = TwsOptionSheet.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_SHEET) }
        if (address.isNullOrBlank() || sheet == null) {
            finish()
            return
        }
        enableEdgeToEdge()
        TwsDeviceManager.init(this)
        setContent {
            TwsSpaceTheme { OptionSheet(address, sheet, onDismiss = ::finish) }
        }
    }

    companion object {
        private const val EXTRA_DEVICE_ADDRESS = "device_address"
        private const val EXTRA_SHEET = "sheet"

        internal fun createIntent(context: Context, address: String, sheet: TwsOptionSheet) =
            Intent(context, TwsOptionSheetActivity::class.java)
                .putExtra(EXTRA_DEVICE_ADDRESS, address)
                .putExtra(EXTRA_SHEET, sheet.name)
    }
}

internal enum class TwsOptionSheet(val titleRes: Int, val unknownRes: Int, val failedRes: Int) {
    EQUALIZER(R.string.eq_preset_title, R.string.eq_preset_unknown, R.string.eq_preset_apply_failed),
    NOISE_STRENGTH(R.string.noise_level_title, R.string.noise_level_unknown, R.string.noise_level_apply_failed);

    fun currentIndex(state: TwsDeviceState?) = when (this) {
        EQUALIZER -> state?.currentEqIndex
        NOISE_STRENGTH -> state?.currentNoiseSetIndex
    }

    fun setIndex(address: String, index: Int) = when (this) {
        EQUALIZER -> TwsDeviceManager.setEqualizer(address, index)
        NOISE_STRENGTH -> TwsDeviceManager.setNoiseIndex(address, index)
    }
}

internal data class NoiseStrengthOption(
    val index: Int,
    val titleRes: Int,
    val summaryRes: Int? = null,
)

internal fun TwsDeviceState.noiseStrengthOptions(
    mode: NoiseControlMode? = currentNoiseMode,
): List<NoiseStrengthOption> {
    val order = listOf("deep", "medium", "light", "smart", "less", "standard", "more")
    return noiseModes.filter { it.mode == mode }
        .distinctBy { it.setIndex }
        .sortedBy { order.indexOf(it.levelId) }
        .mapNotNull { option ->
            val index = option.setIndex
            when (option.levelId) {
                "deep" -> NoiseStrengthOption(index, R.string.noise_level_deep, R.string.noise_level_deep_summary)
                "medium" -> NoiseStrengthOption(index, R.string.noise_level_medium, R.string.noise_level_medium_summary)
                "light" -> NoiseStrengthOption(index, R.string.noise_level_light, R.string.noise_level_light_summary)
                "smart" -> NoiseStrengthOption(index, R.string.noise_level_smart, R.string.noise_level_smart_summary)
                "less" -> NoiseStrengthOption(index, R.string.noise_level_adaptive_less)
                "standard" -> NoiseStrengthOption(index, R.string.noise_level_adaptive_standard)
                "more" -> NoiseStrengthOption(index, R.string.noise_level_adaptive_more)
                else -> null
            }
        }
}

private data class SheetOption(
    val index: Int,
    val title: String,
    val summary: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionSheet(address: String, sheet: TwsOptionSheet, onDismiss: () -> Unit) {
    val devices by TwsDeviceManager.devices.collectAsState()
    val state = devices[address]
    val connected = state?.connectionState == ConnectionState.CONNECTED
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val options = when (sheet) {
        TwsOptionSheet.EQUALIZER -> state?.eqPresets.orEmpty().map {
            SheetOption(it.protocolIndex, it.label())
        }
        TwsOptionSheet.NOISE_STRENGTH -> state?.noiseStrengthOptions().orEmpty().map {
            SheetOption(
                it.index,
                stringResource(it.titleRes),
                it.summaryRes?.let { id -> stringResource(id) },
            )
        }
    }
    val current = sheet.currentIndex(state)
    val ready = current != null && (
        sheet == TwsOptionSheet.EQUALIZER || options.any { it.index == current }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        if (!connected || !ready || failed) {
            Text(
                text = stringResource(when {
                    !connected -> R.string.status_disconnected
                    !ready -> sheet.unknownRes
                    else -> sheet.failedRes
                }),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
        val heading = if (sheet == TwsOptionSheet.NOISE_STRENGTH) R.string.noise_level_sheet_title
            else sheet.titleRes
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).selectableGroup(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp),
        ) {
            item {
                SettingsSection(stringResource(heading)) {
                    options.forEach { option ->
                        item {
                            val selected = option.index == current
                            val enabled = connected && ready && !pending
                            PreferenceRow(
                                title = option.title,
                                summary = option.summary,
                                enabled = enabled,
                                iconContent = {
                                    RadioButton(selected = selected, onClick = null, enabled = enabled)
                                },
                                modifier = Modifier.selectable(
                                    selected = selected,
                                    enabled = enabled,
                                    role = Role.RadioButton,
                                ) {
                                    if (!selected && !pending) {
                                        pending = true
                                        failed = false
                                        scope.launch {
                                            val latest = TwsDeviceManager.devices.value[address]
                                            if (latest?.connectionState == ConnectionState.CONNECTED &&
                                                (sheet == TwsOptionSheet.EQUALIZER ||
                                                    latest.noiseStrengthOptions().any { it.index == option.index })
                                            ) {
                                                sheet.setIndex(address, option.index)?.join()
                                            }
                                            failed = sheet.currentIndex(TwsDeviceManager.devices.value[address]) !=
                                                option.index
                                            pending = false
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
