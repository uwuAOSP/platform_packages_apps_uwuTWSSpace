/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace.protocol.oplus

import android.bluetooth.BluetoothSocket
import androidx.annotation.StringRes
import org.uwuaosp.twsspace.R
import org.uwuaosp.twsspace.catalog.oplus.oplusCatalogEntries
import org.uwuaosp.twsspace.model.DeviceForm
import org.uwuaosp.twsspace.model.EqPreset
import org.uwuaosp.twsspace.model.NoiseControlMode
import org.uwuaosp.twsspace.model.NoiseOption
import org.uwuaosp.twsspace.model.SpatialAudioMode
import org.uwuaosp.twsspace.model.TwsDeviceState
import org.uwuaosp.twsspace.protocol.RfcommConfig
import org.uwuaosp.twsspace.protocol.TwsDeviceProfile
import org.uwuaosp.twsspace.protocol.TwsProtocolSession
import java.util.UUID

internal data class CatalogNoiseNode(
    val modeType: Int,
    val protocolIndex: Int,
    val children: List<CatalogNoiseNode> = emptyList(),
)

internal data class CatalogEqualizer(
    val modeType: Int,
    val protocolIndex: Int,
    val order: Int,
    val minFirmware: Int,
    val colorId: Int,
)

internal data class CatalogModel(
    val productId: String,
    val brand: String,
    val form: String,
    val names: List<String>,
    val uuid: String,
    val noise: List<CatalogNoiseNode> = emptyList(),
    val equalizer: List<CatalogEqualizer> = emptyList(),
    val equalizerCompat: List<CatalogEqualizer> = emptyList(),
    val equalizerByVersion: List<CatalogEqualizer> = emptyList(),
    val gameSoundTypes: List<Int> = emptyList(),
    val flags: Map<String, Int> = emptyMap(),
    val lists: Map<String, List<Int>> = emptyMap(),
) {
    val productIdValue: Int
        get() = productId.toInt(16)

    fun flag(key: String): Int = flags[key] ?: 0
    fun has(key: String): Boolean = flag(key) != 0
    fun intList(key: String): List<Int> = lists[key].orEmpty()
}

internal data class OplusModelDefinition(
    val modelId: String,
    val productIdValue: Int,
    @param:StringRes val marketingNameRes: Int,
    val brand: String,
    val isNeckband: Boolean,
    val bluetoothNames: List<String>,
    val serviceUuids: List<UUID>,
    val noiseModes: List<NoiseOption>,
    val noiseModeParents: Map<NoiseControlMode, Int>,
    val eqPresets: List<EqPreset>,
    val spatialModes: List<SpatialAudioMode>,
    val featureStatusIds: List<Int>,
    val supportsInEarDetection: Boolean,
    val supportsGamingMode: Boolean,
    val gamingFeatureId: Int,
    val supportsDualConnection: Boolean,
    val supportsBassEngine: Boolean,
    val supportsFindEarbuds: Boolean,
) : TwsDeviceProfile {
    override val transport: RfcommConfig
        get() = RfcommConfig(serviceUuids)

    override fun initialState(address: String, bluetoothName: String) = TwsDeviceState(
        address = address,
        bluetoothName = bluetoothName,
        modelId = modelId,
        marketingNameRes = marketingNameRes,
        brand = brand,
        form = if (isNeckband) DeviceForm.NECKBAND else DeviceForm.EARBUDS,
        noiseModes = noiseModes,
        eqPresets = eqPresets,
        supportedSpatialModes = spatialModes,
        hasSpatialV2 = SpatialAudioMode.HEAD_TRACKING in spatialModes,
        supportsBassEngine = supportsBassEngine,
        supportsInEarDetection = supportsInEarDetection,
        supportsGamingMode = supportsGamingMode,
        supportsDualConnection = supportsDualConnection,
        supportsFindEarbuds = supportsFindEarbuds,
    )

    override fun createSession(
        initialState: TwsDeviceState,
        socket: BluetoothSocket,
        onStateUpdate: (TwsDeviceState) -> Unit,
        onDisconnected: (String) -> Unit,
    ): TwsProtocolSession = OplusProtocolSession(
        initialState.address, initialState.bluetoothName, this, socket, onStateUpdate, onDisconnected,
    )
}

internal object OplusServiceUuids {
    val PRIMARY: UUID = UUID.fromString("00001107-D102-11E1-9B23-00025B00A5A5")
    val SECONDARY: UUID = UUID.fromString("0000079A-D102-11E1-9B23-00025B00A5A5")
    val CANDIDATES: List<UUID> = listOf(PRIMARY, SECONDARY)
}

internal object OplusCatalog {
    val definitions: List<OplusModelDefinition> by lazy {
        oplusCatalogEntries.map { (model, marketingNameRes) -> toDefinition(model, marketingNameRes) }
    }

    fun findByProductId(productId: Int): OplusModelDefinition? =
        definitions.firstOrNull { it.productIdValue == productId }

    fun findByBluetoothName(name: String?): OplusModelDefinition? {
        if (name.isNullOrBlank()) return null
        val trimmed = name.trim()
        return definitions.firstOrNull { def ->
            def.bluetoothNames.any { it.equals(trimmed, ignoreCase = true) }
        } ?: definitions.firstOrNull { def ->
            def.bluetoothNames.any { trimmed.contains(it, ignoreCase = true) }
        }
    }

    private fun toDefinition(model: CatalogModel, @StringRes marketingNameRes: Int): OplusModelDefinition {
        val (noiseModes, noiseParents) = buildNoise(model)
        val eqPresets = buildEqualizer(model)
        val spatialTypes = model.intList("spatialTypes").mapNotNull(::oplusSpatialMode).distinct()
        val hasGameMaster = model.gameSoundTypes.isNotEmpty()
        val hasGameMode = hasGameMaster || model.flag("gameMode") == 1 || model.lists.containsKey("gameModeList")

        return OplusModelDefinition(
            modelId = "oplus-${model.productId.lowercase()}",
            productIdValue = model.productIdValue,
            marketingNameRes = marketingNameRes,
            brand = if (model.brand.equals("OnePlus", ignoreCase = true)) "OnePlus" else "OPPO",
            isNeckband = model.form == "N",
            bluetoothNames = model.names,
            serviceUuids = buildServiceUuids(model.uuid),
            noiseModes = noiseModes,
            noiseModeParents = noiseParents,
            eqPresets = eqPresets,
            spatialModes = spatialTypes,
            featureStatusIds = buildStatusIds(model),
            supportsInEarDetection = model.flag("wearDetection") in 1..2,
            supportsGamingMode = hasGameMode,
            gamingFeatureId = if (hasGameMaster) 0x28 else 0x06,
            supportsDualConnection = model.flag("multiDevicesConnect") in 1..2,
            supportsBassEngine = model.flag("bassEngineSupport") == 1,
            supportsFindEarbuds = model.has("heyFindDevice") || model.has("findDevice"),
        )
    }

    private fun buildServiceUuids(configured: String): List<UUID> {
        val primary = if (configured.isBlank()) OplusServiceUuids.PRIMARY else UUID.fromString(configured)
        return listOf(primary) + OplusServiceUuids.CANDIDATES.filter { it != primary }
    }

    private fun buildNoise(model: CatalogModel): Pair<List<NoiseOption>, Map<NoiseControlMode, Int>> {
        val modes = mutableListOf<NoiseOption>()
        val parents = mutableMapOf<NoiseControlMode, Int>()
        val transparencyAliases = mutableListOf<Int>()

        for (node in model.noise) {
            when (node.modeType) {
                1 -> {
                    val reported = (node.children.map { it.protocolIndex } + node.protocolIndex).toSet()
                    modes += NoiseOption(NoiseControlMode.OFF, null, node.protocolIndex, reported)
                    parents[NoiseControlMode.OFF] = node.protocolIndex
                }
                2 -> {
                    val reported = (node.children.map { it.protocolIndex } + node.protocolIndex).toSet()
                    modes += NoiseOption(NoiseControlMode.TRANSPARENCY, null, node.protocolIndex, reported)
                    parents[NoiseControlMode.TRANSPARENCY] = node.protocolIndex
                }
                6 -> transparencyAliases += node.protocolIndex
                5 -> {
                    if (node.children.isEmpty()) {
                        modes += NoiseOption(NoiseControlMode.NOISE_CANCELLATION, null, node.protocolIndex, setOf(node.protocolIndex))
                        parents[NoiseControlMode.NOISE_CANCELLATION] = node.protocolIndex
                    } else {
                        parents[NoiseControlMode.NOISE_CANCELLATION] = node.protocolIndex
                        for (child in node.children) {
                            val levelId = when (child.modeType) {
                                7 -> "smart"
                                4 -> "deep"
                                8 -> "medium"
                                3 -> "light"
                                else -> null
                            }
                            if (levelId != null) {
                                modes += NoiseOption(NoiseControlMode.NOISE_CANCELLATION, levelId, child.protocolIndex, setOf(child.protocolIndex))
                            }
                        }
                    }
                }
                4 -> modes += NoiseOption(NoiseControlMode.NOISE_CANCELLATION, "deep", node.protocolIndex, setOf(node.protocolIndex))
                3 -> modes += NoiseOption(NoiseControlMode.NOISE_CANCELLATION, "light", node.protocolIndex, setOf(node.protocolIndex))
                7 -> modes += NoiseOption(NoiseControlMode.NOISE_CANCELLATION, "smart", node.protocolIndex, setOf(node.protocolIndex))
                10 -> {
                    if (node.children.isEmpty()) {
                        modes += NoiseOption(NoiseControlMode.ADAPTIVE, null, node.protocolIndex, setOf(node.protocolIndex))
                        parents[NoiseControlMode.ADAPTIVE] = node.protocolIndex
                    } else {
                        parents[NoiseControlMode.ADAPTIVE] = node.protocolIndex
                        val defaultLevel = when {
                            node.children.any { it.modeType == 12 } -> "standard"
                            node.children.firstOrNull()?.modeType == 11 -> "less"
                            node.children.firstOrNull()?.modeType == 13 -> "more"
                            else -> "standard"
                        }
                        for (child in node.children) {
                            val levelId = when (child.modeType) {
                                11 -> "less"
                                13 -> "more"
                                else -> "standard"
                            }
                            val reported = if (levelId == defaultLevel) {
                                setOf(child.protocolIndex, node.protocolIndex)
                            } else {
                                setOf(child.protocolIndex)
                            }
                            modes += NoiseOption(NoiseControlMode.ADAPTIVE, levelId, child.protocolIndex, reported)
                        }
                    }
                }
            }
        }

        if (transparencyAliases.isNotEmpty()) {
            val idx = modes.indexOfFirst { it.mode == NoiseControlMode.TRANSPARENCY }
            if (idx >= 0) {
                val existing = modes[idx]
                modes[idx] = existing.copy(reportedIndices = existing.reportedIndices + transparencyAliases)
            }
        }

        if (!parents.containsKey(NoiseControlMode.NOISE_CANCELLATION)) {
            modes.firstOrNull { it.mode == NoiseControlMode.NOISE_CANCELLATION }?.let { first ->
                parents[NoiseControlMode.NOISE_CANCELLATION] = first.setIndex
            }
        }

        return modes to parents
    }

    private fun buildEqualizer(model: CatalogModel): List<EqPreset> {
        val entries = (model.equalizerCompat + model.equalizerByVersion + model.equalizer)
            .withIndex()
            .sortedWith(compareBy<IndexedValue<CatalogEqualizer>> { it.value.order }.thenBy { it.index })
            .map { it.value }

        val altNames = model.flag("equalizer") == 2 ||
            model.names.first() in setOf("OPPO Enco R", "OPPO Enco Air2")
        val seen = mutableSetOf<Int>()
        val result = mutableListOf<EqPreset>()
        for (entry in entries) {
            if (!seen.add(entry.protocolIndex)) continue
            val titleRes = equalizerTitleRes(entry.modeType, altNames, model.names.first()) ?: continue
            result += EqPreset(entry.protocolIndex, entry.modeType, titleRes)
        }
        return result
    }

    private fun equalizerTitleRes(modeType: Int, altNames: Boolean, modelName: String): Int? = when (modeType) {
        1 -> if (altNames) R.string.eq_original_sound else R.string.eq_classic
        2 -> if (altNames) R.string.eq_bass_boost else R.string.eq_dynamic_bass
        3 -> if (altNames) R.string.eq_soft_vocals else R.string.eq_clear_vocals
        4 -> if (modelName == "OPPO Enco R") R.string.eq_gentle else R.string.eq_clear
        26 -> R.string.eq_ultimate_sound
        28 -> R.string.eq_pure_vocals
        29 -> R.string.eq_thundering_bass
        30 -> R.string.eq_dynaudio_featured
        34 -> R.string.eq_vibrant
        40 -> R.string.eq_dynaudio_vocal
        42 -> R.string.eq_dynaudio_original
        43 -> R.string.eq_dynaudio_hi_res
        46 -> R.string.eq_crisp_highs
        in 5..22, 25, 27, in 31..33, 35, 41 -> R.string.eq_preset_number
        else -> null
    }

    private fun buildStatusIds(m: CatalogModel): List<Int> = buildList {
        add(0x05)
        if (m.flag("wearDetection") in 1..2) add(0x04)
        if (m.flag("multiDevicesConnect") in 1..2) add(0x11)
        if (m.flag("highToneQuality") in 1..2) add(0x18)
        if (m.flag("gameMode") == 1 || m.lists.containsKey("gameModeList")) add(0x06)
        if (m.intList("spatialTypes").isNotEmpty()) add(0x1B)
        if (m.flag("bassEngineSupport") == 1) add(0x1D)
        if (m.gameSoundTypes.isNotEmpty()) {
            add(0x27)
            add(0x28)
        }
    }
}
