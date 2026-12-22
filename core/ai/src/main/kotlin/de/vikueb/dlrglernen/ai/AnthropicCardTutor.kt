package de.vikueb.dlrglernen.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.core.http.AsyncStreamResponse
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaRawMessageStreamEvent
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.ai.UntrustedText
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Optional

/**
 * [CardTutor] streaming answers from the Anthropic Messages API (beta endpoint, for server-side refusal fallbacks).
 * Cancelling the collection closes the HTTP stream.
 */
internal class AnthropicCardTutor(
    private val secretStore: SecretStore,
    private val clients: AnthropicClients,
) : CardTutor {
    override fun ask(request: TutorRequest): Flow<AiEvent> =
        callbackFlow {
            var client: AnthropicClient? = null
            var stream: AsyncStreamResponse<BetaRawMessageStreamEvent>? = null
            try {
                val key = secretStore.apiKey(AiProvider.ANTHROPIC)
                if (key == null) {
                    send(AiEvent.Failed(AiError.MissingKey))
                } else {
                    client = clients.create(key)
                    stream =
                        client
                            .async()
                            .beta()
                            .messages()
                            .createStreaming(params(request))
                    stream.subscribe(handler(this))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keystore, client set-up and request building may fail in many ways; the port never throws.
                send(AiEvent.Failed(e.toAiError()))
            }
            if (stream == null) close()
            awaitClose {
                stream?.close()
                client?.close()
            }
        }

    private fun handler(scope: ProducerScope<AiEvent>) =
        object : AsyncStreamResponse.Handler<BetaRawMessageStreamEvent> {
            private val answer = AnswerStream()

            override fun onNext(value: BetaRawMessageStreamEvent) {
                if (answer.full) return
                answer.accept(value)?.let { scope.trySendBlocking(it) }
                if (answer.full) {
                    // Closing the channel closes the stream (awaitClose); the rest of the answer is not read.
                    scope.trySendBlocking(answer.finish())
                    scope.close()
                }
            }

            override fun onComplete(error: Optional<Throwable>) {
                if (answer.full) return
                val failure = error.map<AiEvent> { AiEvent.Failed(it.toAiError()) }
                scope.trySendBlocking(failure.orElseGet { answer.finish() })
                scope.close()
            }
        }

    private fun params(request: TutorRequest): MessageCreateParams =
        MessageCreateParams
            .builder()
            .model(request.selection.model.modelId)
            .maxTokens(MAX_OUTPUT_TOKENS)
            .system(TutorPrompt.SYSTEM)
            // Automatic caching: follow-up questions reuse the cached system prompt, card and history.
            .cacheControl(BetaCacheControlEphemeral.builder().build())
            .outputConfig(BetaOutputConfig.builder().effort(request.selection.model.effort).build())
            .apply {
                if (request.selection.model.hasServerFallback) {
                    addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                    fallbacksDefault()
                }
                TutorPrompt.turns(request).forEach { turn ->
                    val blocks = turn.blocks.map { BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(it).build()) }
                    if (turn.role ==
                        Role.USER
                    ) {
                        addUserMessageOfContentBlockParams(blocks)
                    } else {
                        addAssistantMessageOfContentBlockParams(blocks)
                    }
                }
            }.build()

    companion object {
        /** Caps the cost of one answer (thinking included); a longer answer ends as truncated. */
        const val MAX_OUTPUT_TOKENS = 8_192L
    }
}

/**
 * Turns stream events into [AiEvent]s. Only text deltas are shown, thinking and fallback markers are skipped. Model
 * output is untrusted: invisible characters are removed and the answer is cut at [ChatLimits.MAX_ANSWER_CHARS].
 */
private class AnswerStream {
    private val text = StringBuilder()
    private var stopReason: BetaStopReason? = null
    private var stopped = false

    /** Whether the answer reached its length limit; it then ends as truncated without reading further. */
    var full = false
        private set

    fun accept(event: BetaRawMessageStreamEvent): AiEvent? {
        event.messageDelta().ifPresent { delta -> delta.delta().stopReason().ifPresent { stopReason = it } }
        if (event.isMessageStop()) stopped = true
        val raw =
            event
                .contentBlockDelta()
                .flatMap { it.delta().text() }
                .map { it.text() }
                .orElse("")
        val clean = UntrustedText.sanitize(raw)
        val part = UntrustedText.sanitize(clean, ChatLimits.MAX_ANSWER_CHARS - text.length)
        full = part.length < clean.length || text.length + part.length >= ChatLimits.MAX_ANSWER_CHARS
        if (part.isEmpty()) return null
        text.append(part)
        return AiEvent.Delta(part)
    }

    fun finish(): AiEvent =
        when {
            full -> AiEvent.Completed(text.toString(), truncated = true)
            !stopped -> AiEvent.Failed(AiError.Offline)
            stopReason == BetaStopReason.REFUSAL -> AiEvent.Failed(AiError.Refused)
            text.isBlank() -> AiEvent.Failed(AiError.EmptyAnswer)
            else -> AiEvent.Completed(text.toString(), truncated = stopReason in TRUNCATED)
        }

    private companion object {
        val TRUNCATED = setOf(BetaStopReason.MAX_TOKENS, BetaStopReason.MODEL_CONTEXT_WINDOW_EXCEEDED)
    }
}
