package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.DeckGenerator
import de.vikueb.dlrglernen.domain.generation.GenerationEvent
import de.vikueb.dlrglernen.domain.generation.GenerationRequest
import de.vikueb.dlrglernen.domain.generation.GenerationSource
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * [DeckGenerator] on OpenAI's Responses API (docs/design/phase5b-providers.md §6.6), running the shared
 * [runGeneration]. A PDF is uploaded once to the Files API (`user_data`, expiring after [OpenAiUploads.EXPIRY]) and
 * referenced by every chunk request ahead of the chunk instruction, with an explicit cache breakpoint after it, so the
 * chunks share the document from the cache; [uploads] records and deletes it. Each chunk is a streamed request with
 * the shared prompt, the shared schema in its strict form and `store: false`. Cancelling the collection cancels the
 * running HTTP call.
 */
internal class OpenAiDeckGenerator(
    private val secretStore: SecretStore,
    private val http: OpenAiHttp,
    private val uploads: OpenAiUploads,
    private val io: CoroutineDispatcher,
    private val retry: TransientRetry = TransientRetry(),
) : DeckGenerator {
    override fun generate(request: GenerationRequest): Flow<GenerationEvent> =
        flow {
            val key = secretStore.keyOrNull(AiProvider.OPENAI) ?: return@flow emit(GenerationEvent.Failed(AiError.MissingKey))
            uploads.deleteLeftovers(key)
            runGeneration(request, Backend(key, request), retry)
        }

    private inner class Backend(
        private val key: ApiKey,
        private val request: GenerationRequest,
    ) : GenerationBackend {
        override suspend fun upload(pdf: GenerationSource.Pdf): String =
            http.uploadFile(key, pdf.file, OpenAiUploads.EXPIRY).await(io) { response ->
                if (!response.isSuccessful) throw AiFailure(response.openAiError())
                response.body
                    ?.source()
                    ?.smallJsonObject()
                    ?.string("id")
                    ?.takeIf(OpenAiHttp::isFileId) ?: throw AiFailure(AiError.Unknown)
            }

        override suspend fun record(fileId: String) {
            uploads.record(fileId)
        }

        override suspend fun delete(fileId: String) = uploads.delete(key, fileId)

        override suspend fun ask(
            chunk: GenerationChunk,
            fileId: String?,
        ): ChunkAnswer =
            http.createResponse(key, requestBody(request, chunk, fileId)).await(io) { response ->
                if (!response.isSuccessful) throw AiFailure(response.openAiError())
                val answer = OpenAiJsonAnswer()
                val events = SseEvents(checkNotNull(response.body).source())
                while (!answer.done) answer.accept(events.next() ?: break)
                answer.finish()
            }

        override fun errorOf(e: Exception): AiError = e.toRestError()
    }

    companion object {
        /**
         * The request for one chunk: shared prompt and strict schema; a page range refers to the uploaded file
         * [fileId]. The document comes first and ends the cached prefix (explicit mode: the changing instruction after
         * it is not written to the cache); text has nothing to share across chunks.
         */
        fun requestBody(
            request: GenerationRequest,
            chunk: GenerationChunk,
            fileId: String?,
        ): String =
            buildJsonObject {
                put("model", request.selection.model.openAiModelId)
                putJsonArray("input") {
                    addDeveloperMessage(GeneratorPrompt.system(request.cardMix))
                    addJsonObject {
                        put("role", "user")
                        putJsonArray("content") {
                            when (chunk) {
                                is GenerationChunk.Pages -> {
                                    addJsonObject {
                                        put("type", "input_file")
                                        put("file_id", checkNotNull(fileId).also { require(OpenAiHttp.isFileId(it)) })
                                        putCacheBreakpoint()
                                    }
                                    addInputText(GeneratorPrompt.pdfInstruction(chunk.pages))
                                }

                                is GenerationChunk.Text -> {
                                    addInputText(GeneratorPrompt.textBlock(chunk.text))
                                    addInputText(GeneratorPrompt.TEXT_INSTRUCTION)
                                }
                            }
                        }
                    }
                }
                putJsonObject("text") {
                    putJsonObject("format") {
                        put("type", "json_schema")
                        put("name", "lernkarten")
                        put("strict", true)
                        put("schema", GeneratorPrompt.STRICT_SCHEMA)
                    }
                }
                putExplicitCaching()
                // The same in every request of a run: a different effort would break the cached prefix.
                putResponseSettings(GENERATION_MAX_OUTPUT_TOKENS, "medium")
            }.toString()
    }
}

/**
 * Collects the JSON of a streamed chunk answer. Text over [MAX_JSON_CHARS] counts as cut off (it would never be a card
 * list the app keeps); a refusal, the content filter or a policy block is a refusal.
 */
internal class OpenAiJsonAnswer {
    private val json = StringBuilder()
    private var end: OpenAiEvent? = null
    private var refused = false
    private var tooLong = false

    val done: Boolean get() = end != null || tooLong

    fun accept(data: String) {
        when (val event = OpenAiEvent.parse(data)) {
            is OpenAiEvent.Text -> if (json.length + event.delta.length > MAX_JSON_CHARS) tooLong = true else json.append(event.delta)
            OpenAiEvent.Refusal -> refused = true
            OpenAiEvent.Other -> Unit
            else -> end = event
        }
    }

    fun finish(): ChunkAnswer {
        val end = end
        return when {
            end is OpenAiEvent.Failed && end.error == AiError.Refused -> ChunkAnswer.Refused
            end is OpenAiEvent.Failed -> throw AiFailure(end.error)
            refused -> ChunkAnswer.Refused
            tooLong -> ChunkAnswer.Truncated
            end == null -> throw AiFailure(AiError.Offline)
            end == OpenAiEvent.Completed -> ChunkAnswer.Json(json.toString())
            end is OpenAiEvent.Incomplete && end.reason == OpenAiEvent.CONTENT_FILTER -> ChunkAnswer.Refused
            end is OpenAiEvent.Incomplete && end.reason == OpenAiEvent.MAX_OUTPUT_TOKENS -> ChunkAnswer.Truncated
            else -> throw AiFailure(AiError.Unknown)
        }
    }

    private companion object {
        /** About eight times the text of 32 000 output tokens. */
        const val MAX_JSON_CHARS = 1_000_000
    }
}
