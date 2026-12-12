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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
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
import kotlin.math.roundToInt

/** Hosts a headphone setting picker above the original Bluetooth details page. */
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
    CUSTOM_EQUALIZER(R.string.eq_custom_title, R.string.eq_custom_unknown, R.string.eq_custom_apply_failed),
    GAIN(R.string.gain_title, R.string.gain_unknown, R.string.gain_apply_failed),
    NOISE_STRENGTH(R.string.noise_level_title, R.string.noise_level_unknown, R.string.noise_level_apply_failed);

    fun currentIndex(state: TwsDeviceState?) = when (this) {
        EQUALIZER -> state?.currentEqIndex
        NOISE_STRENGTH -> state?.currentNoiseSetIndex
        GAIN -> state?.gainLevel
        CUSTOM_EQUALIZER -> null
    }

    fun setIndex(address: String, index: Int) = when (this) {
        EQUALIZER -> TwsDeviceManager.setEqualizer(address, index)
        NOISE_STRENGTH -> TwsDeviceManager.setNoiseIndex(address, index)
        GAIN -> TwsDeviceManager.setGain(address, index)
        CUSTOM_EQUALIZER -> null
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
    val order = listOf("deep", "medium", "light", "smart", "less", "standard", "more",
        "normal", "nicehck-deep", "anti-wind", "experimental")
    return noiseModes.filter { it.mode == mode }
        .distinctBy { it.setIndex }
        .sortedBy { order.indexOf(it.levelId).takeIf { index -> index >= 0 } ?: Int.MAX_VALUE }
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
                "normal" -> NoiseStrengthOption(index, R.string.noise_level_normal)
                "nicehck-deep" -> NoiseStrengthOption(index, R.string.noise_level_deep)
                "anti-wind" -> NoiseStrengthOption(index, R.string.noise_level_anti_wind)
                "experimental" -> NoiseStrengthOption(index, R.string.noise_level_experimental)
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
    if (sheet == TwsOptionSheet.CUSTOM_EQUALIZER) {
        CustomEqualizerSheet(address, state, onDismiss)
        return
    }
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
        TwsOptionSheet.GAIN -> state?.gainLevels.orEmpty().map {
            SheetOption(it, stringResource(R.string.gain_level_number, it + 1))
        }
        TwsOptionSheet.CUSTOM_EQUALIZER -> emptyList()
    }
    val current = sheet.currentIndex(state)
    val ready = current != null && options.any { it.index == current }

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
                                                option.index in when (sheet) {
                                                    TwsOptionSheet.EQUALIZER -> latest.eqPresets.map { it.protocolIndex }
                                                    TwsOptionSheet.GAIN -> latest.gainLevels
                                                    TwsOptionSheet.NOISE_STRENGTH -> latest.noiseStrengthOptions().map { it.index }
                                                    else -> emptyList()
                                                }
                                            ) {
                                                sheet.setIndex(address, option.index)?.join()
                                            }
                                             val actual = TwsDeviceManager.devices.value[address]
                                             failed = actual?.connectionState != ConnectionState.CONNECTED ||
                                                 sheet.currentIndex(actual) != option.index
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomEqualizerSheet(address: String, state: TwsDeviceState?, onDismiss: () -> Unit) {
    val curve = state?.customEqualizer
    val frequencies = curve?.bands?.map { it.frequencyHz }.orEmpty()
    var gains by remember(address, frequencies) { mutableStateOf(curve?.bands?.map { it.gainTenths }.orEmpty()) }
    var pending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ready = state?.connectionState == ConnectionState.CONNECTED && curve != null && state.currentEqIndex != null
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
    ) {
        Text(stringResource(R.string.eq_custom_title), style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        if (!ready || failed) {
            Text(stringResource(when {
                state?.connectionState != ConnectionState.CONNECTED -> R.string.status_disconnected
                failed -> R.string.eq_custom_apply_failed
                else -> R.string.eq_custom_unknown
            }),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        }
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)) {
            frequencies.forEachIndexed { index, frequency ->
                item {
                    Text(stringResource(R.string.eq_band_gain, frequency, gains[index] / 10f))
                    Slider(
                        value = gains[index].toFloat(),
                        onValueChange = { value ->
                            gains = gains.toMutableList().also { it[index] = value.roundToInt() }
                            failed = false
                        },
                        valueRange = (curve?.minGainTenths ?: -120).toFloat()..(curve?.maxGainTenths ?: 30).toFloat(),
                        enabled = ready && !pending,
                    )
                }
            }
        }
        Button(
            enabled = ready && !pending,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            onClick = {
                pending = true
                failed = false
                val requested = gains.toList()
                scope.launch {
                    try {
                        failed = TwsDeviceManager.setCustomEqualizer(address, requested)?.await() != true
                    } finally {
                        pending = false
                    }
                }
            },
        ) {
            Text(stringResource(R.string.eq_apply))
        }
    }
}
