package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.DeckGenerator
import de.vikueb.dlrglernen.domain.generation.GenerationEvent
import de.vikueb.dlrglernen.domain.generation.GenerationRequest
import de.vikueb.dlrglernen.domain.generation.GenerationSource
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl
import okhttp3.Response
import java.time.Duration

/**
 * [DeckGenerator] on the Gemini API (docs/design/phase5b-providers.md §5), running the shared [runGeneration]. A PDF
 * is uploaded once with the resumable Files API (only to the API's own host), awaited until Google has processed it,
 * and referenced by every chunk request ahead of the chunk instruction, so the requests share a prefix for Google's
 * implicit cache; [uploads] records and deletes it. Each chunk is a streamed `streamGenerateContent` request with the
 * shared prompt, the shared schema (references inlined) and `store: false`. Cancelling the collection cancels the
 * running HTTP call.
 */
internal class GeminiDeckGenerator(
    private val secretStore: SecretStore,
    private val http: GeminiHttp,
    private val uploads: GeminiUploads,
    private val io: CoroutineDispatcher,
    private val pollInterval: Duration = Duration.ofSeconds(2),
    private val maxPolls: Int = 60,
) : DeckGenerator {
    override fun generate(request: GenerationRequest): Flow<GenerationEvent> =
        flow {
            val key = suspendRunCatching { secretStore.apiKey(AiProvider.GEMINI) }.getOrNull()
            if (key == null) {
                emit(GenerationEvent.Failed(AiError.MissingKey))
                return@flow
            }
            uploads.deleteLeftovers(key)
            runGeneration(request, Backend(key, request))
        }

    private inner class Backend(
        private val key: ApiKey,
        private val request: GenerationRequest,
    ) : GenerationBackend {
        /** Files that were already processed when the upload finished. */
        private val active = mutableSetOf<String>()

        /** The session [beginUpload] started; the file exists only once [upload] has finalized it. */
        private var uploadUrl: HttpUrl? = null

        override suspend fun beginUpload(pdf: GenerationSource.Pdf) {
            // The private copy's random name is sent, never the user's file name.
            uploadUrl =
                http.startUpload(key, pdf.file.length(), pdf.file.name).await(io) { response ->
                    if (!response.isSuccessful) throw GeminiFailure(response.geminiError())
                    http.uploadUrl(response.header(UPLOAD_URL_HEADER)) ?: throw GeminiFailure(AiError.Unknown)
                }
        }

        override suspend fun upload(pdf: GenerationSource.Pdf): String {
            val file = http.upload(checkNotNull(uploadUrl), pdf.file).await(io) { it.file() }
            val name = file.string("name")?.takeIf(GeminiHttp::isFileName) ?: throw GeminiFailure(AiError.Unknown)
            if (file.string("state") == ACTIVE) active += name
            return name
        }

        override suspend fun record(fileId: String) {
            uploads.record(fileId)
        }

        /** Google processes a new file first; it may be referenced only once it is active. */
        override suspend fun prepare(fileId: String) {
            if (fileId in active) return
            repeat(maxPolls) {
                delay(pollInterval.toMillis())
                when (http.getFile(key, fileId).await(io) { it.file() }.string("state")) {
                    ACTIVE -> return
                    FAILED -> throw GeminiFailure(AiError.InvalidRequest)
                }
            }
            throw GeminiFailure(AiError.Overloaded)
        }

        override suspend fun delete(fileId: String) = uploads.delete(key, fileId)

        override suspend fun ask(
            chunk: GenerationChunk,
            fileId: String?,
        ): ChunkAnswer {
            val answer = GeminiJsonAnswer()
            var token: String? = null
            repeat(MAX_CONTINUATIONS + 1) {
                stream(chunk, fileId, token, answer)
                token = answer.continuation ?: return answer.finish()
                answer.nextHop()
            }
            // Still not complete: retried in halves like an answer cut off at the output limit.
            return ChunkAnswer.Truncated
        }

        /** One request of [chunk]; with [token] it resumes the answer collected in [answer]. */
        private suspend fun stream(
            chunk: GenerationChunk,
            fileId: String?,
            token: String?,
            answer: GeminiJsonAnswer,
        ) = http
            .streamGenerateContent(key, request.selection.model.geminiModelId, requestBody(request, chunk, fileId, token))
            .await(io) { response ->
                if (!response.isSuccessful) throw GeminiFailure(response.geminiError(refersToFile = chunk is GenerationChunk.Pages))
                val events = SseEvents(checkNotNull(response.body).source())
                while (!answer.done) answer.accept(events.next() ?: break)
            }

        override fun errorOf(e: Exception): AiError = e.toGeminiError()
    }

    /** The `file` of an upload or `files.get` answer. */
    private fun Response.file() =
        if (!isSuccessful) {
            throw GeminiFailure(geminiError())
        } else {
            body?.source()?.smallJsonObject()?.let { it.obj("file") ?: it } ?: throw GeminiFailure(AiError.Unknown)
        }

    companion object {
        private const val UPLOAD_URL_HEADER = "x-goog-upload-url"
        private const val ACTIVE = "ACTIVE"
        private const val FAILED = "FAILED"

        /**
         * Continuation requests after the first per chunk ("CONTINUATION": the per-request limit was reached, the
         * answer can be resumed); a chunk that still is not complete is halved.
         */
        private const val MAX_CONTINUATIONS = 3

        /**
         * The request for one chunk: shared prompt and schema; a page range refers to the uploaded file [fileName].
         * A [continuationToken] resumes an answer: the contents must be identical, and `maxOutputTokens` stays the same,
         * as it counts across all requests of the answer (api-reference/generate-content).
         */
        fun requestBody(
            request: GenerationRequest,
            chunk: GenerationChunk,
            fileName: String?,
            continuationToken: String? = null,
        ): String =
            buildJsonObject {
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") { addJsonObject { put("text", GeneratorPrompt.system(request.cardMix)) } }
                }
                putJsonArray("contents") {
                    addJsonObject {
                        put("role", "user")
                        putJsonArray("parts") {
                            when (chunk) {
                                is GenerationChunk.Pages -> {
                                    // The document first: system prompt and document are the prefix every chunk shares.
                                    addJsonObject {
                                        putJsonObject("fileData") {
                                            put("mimeType", "application/pdf")
                                            put("fileUri", GeminiHttp.fileUri(checkNotNull(fileName)))
                                        }
                                    }
                                    addJsonObject { put("text", GeneratorPrompt.pdfInstruction(chunk.pages)) }
                                }

                                is GenerationChunk.Text -> {
                                    addJsonObject { put("text", GeneratorPrompt.textBlock(chunk.text)) }
                                    addJsonObject { put("text", GeneratorPrompt.TEXT_INSTRUCTION) }
                                }
                            }
                        }
                    }
                }
                putJsonObject("generationConfig") {
                    put("maxOutputTokens", GENERATION_MAX_OUTPUT_TOKENS)
                    put("responseMimeType", "application/json")
                    put("responseJsonSchema", GeneratorPrompt.INLINED_SCHEMA)
                    // The same in every request of a run: a different level would break the implicit cache.
                    putJsonObject("thinkingConfig") { put("thinkingLevel", "MEDIUM") }
                }
                // Overrides the project's logging setting: documents and cards stay unlogged.
                put("store", false)
                continuationToken?.let { put("continuationToken", it) }
            }.toString()
    }
}

/**
 * Collects the JSON of a streamed chunk answer, across the requests that resume it ([continuation], [nextHop]). Text
 * over [MAX_JSON_CHARS] in all counts as cut off (it would never be a card list the app keeps); a blocked prompt or a
 * filter's finish reason is a refusal.
 */
internal class GeminiJsonAnswer {
    private val json = StringBuilder()
    private var finishReason: String? = null
    private var continuationToken: String? = null
    private var failure: AiError? = null
    private var tooLong = false

    val done: Boolean get() = failure != null || tooLong

    /** The token to resume the answer with, if the last request stopped at its limit and sent one. */
    val continuation: String?
        get() = continuationToken?.takeIf { finishReason == CONTINUATION && failure == null && !tooLong }

    fun accept(data: String) {
        val chunk = GeminiChunk.parse(data)
        failure = chunk.failure
        if (failure != null) return
        chunk.finishReason?.let { finishReason = it }
        chunk.continuationToken?.let { continuationToken = it }
        if (json.length + chunk.text.length > MAX_JSON_CHARS) tooLong = true else json.append(chunk.text)
    }

    /** The next request resumes the answer: its text is appended, its own finish reason counts. */
    fun nextHop() {
        finishReason = null
        continuationToken = null
    }

    fun finish(): ChunkAnswer {
        val failure = failure
        val reason = finishReason
        return when {
            failure == AiError.Refused -> ChunkAnswer.Refused
            failure != null -> throw GeminiFailure(failure)
            tooLong -> ChunkAnswer.Truncated
            reason == null -> throw GeminiFailure(AiError.Offline)
            reason in GeminiChunk.REFUSED -> ChunkAnswer.Refused
            reason in TRUNCATED -> ChunkAnswer.Truncated
            reason == "STOP" -> ChunkAnswer.Json(json.toString())
            else -> throw GeminiFailure(AiError.Unknown)
        }
    }

    private companion object {
        /** About eight times the text of 32 000 output tokens. */
        const val MAX_JSON_CHARS = 1_000_000

        const val CONTINUATION = "CONTINUATION"

        /** The output limit, or the per-request limit without a way to resume: the JSON is incomplete. */
        val TRUNCATED = setOf("MAX_TOKENS", CONTINUATION)
    }
}
