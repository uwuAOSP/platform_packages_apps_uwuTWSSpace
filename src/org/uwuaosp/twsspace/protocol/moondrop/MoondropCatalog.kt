/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: GPL-3.0-only
 */

package org.uwuaosp.twsspace.protocol.moondrop

import android.bluetooth.BluetoothSocket
import org.uwuaosp.twsspace.R
import org.uwuaosp.twsspace.model.DeviceForm
import org.uwuaosp.twsspace.model.NoiseControlMode
import org.uwuaosp.twsspace.model.NoiseOption
import org.uwuaosp.twsspace.model.TwsDeviceState
import org.uwuaosp.twsspace.protocol.RfcommConfig
import org.uwuaosp.twsspace.protocol.TwsDeviceProfile
import java.util.Locale
import java.util.UUID

internal data class MoondropProfile(
    val id: String,
    val titleRes: Int,
    val names: List<String>,
    val form: DeviceForm = DeviceForm.EARBUDS,
    val ancFeature: Int? = null,
    val noiseOptions: List<NoiseOption> = emptyList(),
    val channel: Int? = null,
    val peq: Boolean = false,
) : TwsDeviceProfile {
    override val transport = RfcommConfig(
        listOf(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")),
        insecure = true,
        channel = channel,
    )

    override fun initialState(address: String, bluetoothName: String) = TwsDeviceState(
        address = address,
        bluetoothName = bluetoothName,
        modelId = "moondrop-$id",
        marketingNameRes = titleRes,
        brand = "MOONDROP",
        form = form,
    )

    override fun createSession(
        initialState: TwsDeviceState,
        socket: BluetoothSocket,
        onStateUpdate: (TwsDeviceState) -> Unit,
        onDisconnected: (String) -> Unit,
    ) = MoondropProtocolSession(this, initialState, socket, onStateUpdate, onDisconnected)
}

internal object MoondropCatalog {
    private fun modes(write: List<Int>, read: List<Int>) = write.mapIndexed { index, value ->
        val (mode, level) = when (index) {
            0 -> NoiseControlMode.OFF to null
            1 -> NoiseControlMode.NOISE_CANCELLATION to if (write.size > 3) "normal" else null
            2 -> NoiseControlMode.TRANSPARENCY to null
            3 -> NoiseControlMode.NOISE_CANCELLATION to "anti-wind"
            else -> NoiseControlMode.ADAPTIVE to null
        }
        NoiseOption(mode, level, value, setOf(read[index]))
    }

    private val edgeModes = modes(listOf(1, 2, 4), listOf(0, 1, 2))
    private val travelModes = modes(listOf(1, 2, 4, 3), listOf(0, 1, 2, 3))
    private val edge2Modes = modes(listOf(0, 1, 2, 3, 4), listOf(0, 1, 2, 3, 4))
    private val puddingModes = modes(listOf(0, 4, 2, 3, 1), listOf(0, 4, 2, 3, 1))

    // Only known per-model ANC maps permit writes. Catalog-only models still expose valid EQ/battery replies.
    val profiles = listOf(
        MoondropProfile("edge-2", R.string.model_moondrop_edge2, listOf("EDGE2", "EDGE 2", "羽翼 EDGE2"),
            DeviceForm.HEADPHONES, 32, edge2Modes, 1),
        MoondropProfile("edge", R.string.model_moondrop_edge, listOf("EDGE", "羽翼", "羽翼 EDGE"),
            DeviceForm.HEADPHONES, 8, edgeModes, 1, peq = true),
        MoondropProfile("space-travel-2-ultra", R.string.model_moondrop_space_travel2_ultra,
            listOf("SPACE TRAVEL 2 ULTRA", "太空漫游2 ULTRA", "ST2 ULTRA"), ancFeature = 8, noiseOptions = travelModes),
        MoondropProfile("space-travel-2", R.string.model_moondrop_space_travel2,
            listOf("SPACE TRAVEL 2", "太空漫游2", "ST2"), ancFeature = 8, noiseOptions = travelModes, peq = true),
        MoondropProfile("golden-ages-2", R.string.model_moondrop_golden_ages2,
            listOf("GOLDEN AGES 2", "GOLDENAGES2", "梦回2", "GA2"), ancFeature = 8, noiseOptions = travelModes),
        MoondropProfile("golden-ages", R.string.model_moondrop_golden_ages,
            listOf("GOLDEN AGES", "梦回", "梦回1979"), ancFeature = 8, noiseOptions = travelModes),
        MoondropProfile("pudding", R.string.model_moondrop_pudding,
            listOf("PUDDING", "MD-TWS-056", "布丁"), ancFeature = 32, noiseOptions = puddingModes),
        MoondropProfile("robin", R.string.model_moondrop_robin,
            listOf("ROBIN", "ROBIN'S EARPHONES", "知更鸟"), ancFeature = 8, noiseOptions = edgeModes),
        MoondropProfile("nekocake", R.string.model_moondrop_nekocake,
            listOf("NEKOCAKE", "NEKO CAKE", "猫饼"), channel = 1),
        MoondropProfile("ucts", R.string.model_moondrop_ucts, listOf("U.C.T.S", "UCTS", "MD-OWS-014")),
        MoondropProfile("space-travel", R.string.model_moondrop_space_travel, listOf("SPACE TRAVEL", "太空漫游")),
        MoondropProfile("moca", R.string.model_moondrop_moca, listOf("MOCA", "猫咖")),
        MoondropProfile("pill", R.string.model_moondrop_pill, listOf("PILL", "MUSIC PILL", "音乐胶囊")),
        MoondropProfile("ultrasonic", R.string.model_moondrop_ultrasonic, listOf("ULTRASONIC", "超声波")),
        MoondropProfile("alice", R.string.model_moondrop_alice, listOf("ALICE", "爱丽丝")),
        MoondropProfile("sparks", R.string.model_moondrop_sparks, listOf("SPARKS", "火花")),
        MoondropProfile("voyager", R.string.model_moondrop_voyager, listOf("VOYAGER", "旅行者"), DeviceForm.HEADPHONES),
        MoondropProfile("littlewhite", R.string.model_moondrop_littlewhite, listOf("LITTLEWHITE"), DeviceForm.NECKBAND),
    )

    fun find(name: String): MoondropProfile? {
        val normalized = normalize(name)
        val modelName = normalized.removePrefix("moondrop").removePrefix("水月雨")
        return profiles.mapNotNull { profile ->
            val score = profile.names.map(::normalize).filter {
                modelName == it
            }.maxOfOrNull { it.length }
            score?.let { profile to it }
        }.maxByOrNull { it.second }?.first
    }

    private fun normalize(name: String) = name.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
}
