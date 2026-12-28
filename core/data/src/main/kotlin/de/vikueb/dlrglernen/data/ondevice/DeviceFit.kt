package de.vikueb.dlrglernen.data.ondevice

import de.vikueb.dlrglernen.domain.ai.OnDeviceModel

/** The ABIs the app ships the LiteRT-LM runtime for (its native libraries exist for these only). */
private val RUNTIME_ABIS = setOf("arm64-v8a", "x86_64")

/** The model for a device with [totalMemoryBytes] and the [abis] it supports (`Build.SUPPORTED_ABIS`). */
internal fun deviceModel(
    totalMemoryBytes: Long,
    abis: List<String>,
): OnDeviceModel? = OnDeviceModel.forDevice(totalMemoryBytes, runtimeAvailable = abis.any { it in RUNTIME_ABIS })
