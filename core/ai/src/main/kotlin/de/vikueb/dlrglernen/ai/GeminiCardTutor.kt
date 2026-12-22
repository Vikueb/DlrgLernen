package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.buffer
import java.io.EOFException
import java.io.IOException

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
        callbackFlow {
            var call: Call? = null
            try {
                val key = secretStore.apiKey(AiProvider.GEMINI)
                if (key == null) {
                    send(AiEvent.Failed(AiError.MissingKey))
                } else {
                    val started = http.streamGenerateContent(key, request.selection.model.geminiModelId, requestBody(request))
                    call = started
                    launch(ioDispatcher) { stream(started) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keystore and request building may fail in many ways; the port never throws.
                send(AiEvent.Failed(if (e is IOException) AiError.Offline else AiError.Unknown))
            }
            if (call == null) close()
            awaitClose { call?.cancel() }
        }

    /** Reads the event stream of [call], sends its events and closes the channel after the last one. */
    private suspend fun ProducerScope<AiEvent>.stream(call: Call) {
        val last =
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        AiEvent.Failed(response.geminiError())
                    } else {
                        val answer = GeminiAnswer()
                        val source = CappedSource(checkNotNull(response.body).source(), MAX_RESPONSE_BYTES).buffer()
                        val data = StringBuilder()
                        while (!answer.done) {
                            val line = source.nextLine() ?: break
                            when {
                                line.isEmpty() && data.isNotEmpty() -> {
                                    answer.accept(data.toString())?.let { send(it) }
                                    data.clear()
                                }

                                line.startsWith("data:") -> {
                                    if (data.isNotEmpty()) data.append('\n')
                                    data.append(line.removePrefix("data:").removePrefix(" "))
                                    if (data.length > MAX_EVENT_CHARS) throw MalformedStream()
                                }
                            }
                        }
                        if (!answer.done && data.isNotEmpty()) answer.accept(data.toString())?.let { send(it) }
                        answer.finish()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: MalformedStream) {
                AiEvent.Failed(AiError.Unknown)
            } catch (_: IOException) {
                AiEvent.Failed(AiError.Offline)
            } catch (_: Exception) {
                AiEvent.Failed(AiError.Unknown)
            }
        send(last)
        close()
    }

    /** The next line without its line break, or null at the end; a line that is too long or cut off is malformed. */
    private fun BufferedSource.nextLine(): String? =
        when {
            exhausted() -> {
                null
            }

            else -> {
                try {
                    readUtf8LineStrict(MAX_LINE_BYTES)
                } catch (_: EOFException) {
                    throw MalformedStream()
                }
            }
        }

    /** The stream breaks the limits below: not Google's format, so not read further. */
    private class MalformedStream : IOException()

    /** Fails with [MalformedStream] once more than [max] bytes were read. */
    private class CappedSource(
        delegate: Source,
        private val max: Long,
    ) : ForwardingSource(delegate) {
        private var total = 0L

        override fun read(
            sink: Buffer,
            byteCount: Long,
        ): Long =
            super.read(sink, byteCount).also { read ->
                if (read > 0) total += read
                if (total > max) throw MalformedStream()
            }
    }

    companion object {
        /** Limits that bound the memory a broken or hostile stream can take; real answers stay far below them. */
        private const val MAX_LINE_BYTES = 1024L * 1024
        private const val MAX_EVENT_CHARS = 1024 * 1024
        private const val MAX_RESPONSE_BYTES = 16L * 1024 * 1024

        /** The request for [request]: the shared prompt as `systemInstruction` and `contents`. */
        fun requestBody(request: TutorRequest): String =
            buildJsonObject {
                putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", TutorPrompt.system(request)) } } }
                putJsonArray("contents") {
                    TutorPrompt.turns(request).forEach { turn ->
                        addJsonObject {
                            put("role", if (turn.role == Role.USER) "user" else "model")
                            putJsonArray("parts") { turn.blocks.forEach { block -> addJsonObject { put("text", block) } } }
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
internal class GeminiAnswer {
    private val text = AnswerText()
    private var finishReason: String? = null
    private var failure: AiError? = null

    /** Whether nothing more is to be read: the answer is full or failed. */
    val done: Boolean get() = text.full || failure != null

    fun accept(data: String): AiEvent.Delta? {
        val chunk = parseJsonObject(data)
        val error = chunk?.obj("error")
        val candidate = chunk?.array("candidates")?.firstOrNull() as? JsonObject
        failure =
            when {
                chunk == null -> AiError.Unknown
                error != null -> geminiError((error["code"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0, error)
                chunk.obj("promptFeedback")?.string("blockReason") != null -> AiError.Refused
                else -> null
            }
        if (failure != null || candidate == null) return null
        candidate.string("finishReason")?.let { finishReason = it }
        val visible =
            candidate
                .obj("content")
                ?.array("parts")
                .orEmpty()
                .mapNotNull { it as? JsonObject }
                .filterNot { (it["thought"] as? JsonPrimitive)?.content == "true" }
                .mapNotNull { it.string("text") }
                .joinToString("")
        return text.append(visible)
    }

    fun finish(): AiEvent {
        val failure = failure
        val reason = finishReason
        return when {
            failure != null -> AiEvent.Failed(failure)
            text.full -> AiEvent.Completed(text.value, truncated = true)
            reason == null -> AiEvent.Failed(AiError.Offline)
            reason in REFUSED -> AiEvent.Failed(AiError.Refused)
            text.isBlank -> AiEvent.Failed(AiError.EmptyAnswer)
            reason == "STOP" -> AiEvent.Completed(text.value, truncated = false)
            reason == "MAX_TOKENS" -> AiEvent.Completed(text.value, truncated = true)
            else -> AiEvent.Failed(AiError.Unknown)
        }
    }

    private companion object {
        /** Finish reasons of Google's filters: the answer is withheld, like an Anthropic refusal. */
        val REFUSED = setOf("SAFETY", "RECITATION", "LANGUAGE", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII")
    }
}
