package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * [CardTutor] streaming answers from the Gemini API (`streamGenerateContent?alt=sse`). The prompt is the shared
 * [TutorPrompt]; nothing is cached server-side and the request asks Google not to log it (`store: false`). Cancelling
 * the collection cancels the HTTP call; the blocking read runs on [ioDispatcher].
 */
internal class GeminiCardTutor(
    private val secretStore: SecretStore,
    private val http: GeminiHttp,
    private val ioDispatcher: CoroutineDispatcher,
) : CardTutor {
    override fun ask(request: TutorRequest): Flow<AiEvent> =
        streamedAnswer(
            secretStore,
            AiProvider.GEMINI,
            ioDispatcher,
            start = { http.streamGenerateContent(it, request.selection.model.geminiModelId, requestBody(request)) },
            answer = ::GeminiAnswer,
            errorOf = { it.geminiError() },
        )

    companion object {
        /** The request for [request]: the shared prompt as `systemInstruction` and `contents`. */
        fun requestBody(request: TutorRequest): String =
            buildJsonObject {
                putSystemInstruction(TutorPrompt.system(request))
                putJsonArray("contents") {
                    TutorPrompt.turns(request).forEach { turn ->
                        addJsonObject {
                            put("role", if (turn.role == Role.USER) "user" else "model")
                            putJsonArray("parts") { turn.blocks.forEach { addText(it) } }
                        }
                    }
                }
                putJsonObject("generationConfig") {
                    put("maxOutputTokens", TUTOR_MAX_OUTPUT_TOKENS)
                    putJsonObject("thinkingConfig") { put("thinkingLevel", request.selection.model.geminiThinkingLevel) }
                }
                // Overrides the project's logging setting (on by default for new projects): chat questions stay unlogged.
                put("store", false)
            }.toString()
    }
}

/**
 * Turns `GenerateContentResponse` chunks into [AiEvent]s. Only visible text is used (thoughts are skipped); a safety
 * block of the question or the answer is a refusal, an `error` object fails the answer.
 */
internal class GeminiAnswer : StreamedAnswer {
    private val text = AnswerText()
    private var finishReason: String? = null
    private var failure: AiError? = null

    override val done: Boolean get() = text.full || failure != null

    override fun accept(data: String): AiEvent.Delta? {
        val chunk = GeminiChunk.parse(data)
        failure = chunk.failure
        if (failure != null) return null
        chunk.finishReason?.let { finishReason = it }
        return text.append(chunk.text)
    }

    override fun finish(): AiEvent {
        val failure = failure
        val reason = finishReason
        return when {
            failure != null -> AiEvent.Failed(failure)
            text.full -> AiEvent.Completed(text.value, truncated = true)
            reason == null -> AiEvent.Failed(AiError.Offline)
            reason in GeminiChunk.REFUSED -> AiEvent.Failed(AiError.Refused)
            text.isBlank -> AiEvent.Failed(AiError.EmptyAnswer)
            reason == "STOP" -> AiEvent.Completed(text.value, truncated = false)
            reason == "MAX_TOKENS" -> AiEvent.Completed(text.value, truncated = true)
            else -> AiEvent.Failed(AiError.Unknown)
        }
    }
}
