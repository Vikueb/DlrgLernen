package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The parts of one `GenerateContentResponse` chunk the app uses. */
internal class GeminiChunk(
    /** An `error` object, unreadable JSON, or a blocked prompt ([AiError.Refused]). */
    val failure: AiError?,
    val finishReason: String?,
    /** The visible text of the first candidate; thoughts are skipped. */
    val text: String,
    /** Sent with the finish reason `CONTINUATION`: passed back, it resumes the answer. */
    val continuationToken: String? = null,
) {
    companion object {
        fun parse(data: String): GeminiChunk {
            val chunk = parseJsonObject(data)
            val error = chunk?.obj("error")
            val failure =
                when {
                    chunk == null -> AiError.Unknown
                    error != null -> geminiError((error["code"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0, error)
                    chunk.obj("promptFeedback")?.string("blockReason") != null -> AiError.Refused
                    else -> null
                }
            val candidate = chunk?.array("candidates")?.firstOrNull() as? JsonObject
            if (failure != null || candidate == null) return GeminiChunk(failure, null, "")
            val visible =
                candidate
                    .obj("content")
                    ?.array("parts")
                    .orEmpty()
                    .mapNotNull { it as? JsonObject }
                    .filterNot { (it["thought"] as? JsonPrimitive)?.content == "true" }
                    .mapNotNull { it.string("text") }
                    .joinToString("")
            return GeminiChunk(null, candidate.string("finishReason"), visible, candidate.string("continuationToken"))
        }

        /** Finish reasons of Google's filters: the answer is withheld, like an Anthropic refusal. */
        val REFUSED = setOf("SAFETY", "RECITATION", "LANGUAGE", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII")
    }
}
