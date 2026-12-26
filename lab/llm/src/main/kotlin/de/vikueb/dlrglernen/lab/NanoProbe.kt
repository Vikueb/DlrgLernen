package de.vikueb.dlrglernen.lab

import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation

/** What ML Kit reports about Gemini Nano on this device. */
suspend fun probeNano(): String {
    val model = Generation.getClient()
    return try {
        val status = model.checkStatus()
        val details =
            if (status == FeatureStatus.AVAILABLE) {
                ", Modell ${model.getBaseModelName()}, Grenze ${model.getTokenLimit()} Tokens"
            } else {
                ""
            }
        "Gemini Nano: ${nanoStatusLabel(status)}$details"
    } catch (e: Exception) {
        // A missing AICore or Play services surfaces as an exception; for the probe that is a result, not a crash.
        "Gemini Nano: Fehler ${e.javaClass.simpleName}: ${e.message}"
    } finally {
        model.close()
    }
}
