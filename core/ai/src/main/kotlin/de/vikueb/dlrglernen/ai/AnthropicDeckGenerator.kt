package de.vikueb.dlrglernen.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.errors.NotFoundException
import com.anthropic.helpers.BetaMessageAccumulator
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaRequestDocumentBlock
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import com.anthropic.models.files.FileUploadParams
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.generation.DeckGenerator
import de.vikueb.dlrglernen.domain.generation.GeneratedCards
import de.vikueb.dlrglernen.domain.generation.GenerationEvent
import de.vikueb.dlrglernen.domain.generation.GenerationRequest
import de.vikueb.dlrglernen.domain.generation.GenerationSource
import de.vikueb.dlrglernen.domain.generation.MAX_GENERATED_CARDS
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.domain.generation.chunkText
import de.vikueb.dlrglernen.domain.generation.pdfChunks
import de.vikueb.dlrglernen.domain.generation.readGeneratedCards
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * [DeckGenerator] on the Anthropic Messages API. A PDF is uploaded once with the Files API (with an expiry as a
 * safety net) and referenced by every chunk request as a cached document, together with the chunk's page range; the
 * file is deleted when the run ends in any way. Its id is recorded in [pendingUploads] right after the upload, so a
 * run interrupted by the process dying is cleaned up by the next one. Text is sent chunk by chunk as an escaped data
 * block. Chunks run one after another (cache hits, rate limits). Blocking SDK calls run on [io] and are interrupted
 * on cancellation.
 */
internal class AnthropicDeckGenerator(
    private val secretStore: SecretStore,
    private val clients: AnthropicClients,
    private val pendingUploads: PendingUploads,
    private val io: CoroutineDispatcher,
) : DeckGenerator {
    override fun generate(request: GenerationRequest): Flow<GenerationEvent> =
        flow {
            val key =
                try {
                    secretStore.apiKey()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            if (key == null) {
                emit(GenerationEvent.Failed(AiError.MissingKey))
                return@flow
            }
            val client = clients.create(key)
            try {
                deleteLeftovers(client)
                when (val source = request.source) {
                    is GenerationSource.Pdf -> generatePdf(client, request, source)
                    is GenerationSource.Text -> generateText(client, request, source)
                }
            } finally {
                client.close()
            }
        }

    private suspend fun FlowCollector<GenerationEvent>.generatePdf(
        client: AnthropicClient,
        request: GenerationRequest,
        source: GenerationSource.Pdf,
    ) {
        emit(GenerationEvent.Uploading)
        val fileId =
            try {
                // Not cancellable: once Anthropic has the file, its id must reach the finally below to delete it.
                // Cancelling therefore waits for the upload's answer (bounded by the client's timeouts).
                withContext(NonCancellable) { blocking { upload(client, source) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(GenerationEvent.Failed(e.toAiError()))
                return
            }
        try {
            withContext(NonCancellable) { recordUpload(fileId) }
            currentCoroutineContext().ensureActive()
            val chunks = pdfChunks(source.pageCount).map { Chunk.Pages(fileId, it) }
            run(client, request, chunks)
        } finally {
            withContext(NonCancellable) { delete(client, fileId) }
        }
    }

    private suspend fun FlowCollector<GenerationEvent>.generateText(
        client: AnthropicClient,
        request: GenerationRequest,
        source: GenerationSource.Text,
    ) {
        val chunks = chunkText(source.text)
        if (chunks == null) {
            emit(GenerationEvent.Failed(AiError.RequestTooLarge))
            return
        }
        run(client, request, chunks.map(Chunk::Text))
    }

    /** Generates [chunks] from [GenerationRequest.firstChunk] on; stops at the first failed chunk. */
    private suspend fun FlowCollector<GenerationEvent>.run(
        client: AnthropicClient,
        request: GenerationRequest,
        chunks: List<Chunk>,
    ) {
        val known = request.known.toMutableList()
        for (index in request.firstChunk until chunks.size) {
            val chunk = chunks[index]
            emit(GenerationEvent.ChunkStarted(index, chunks.size, chunk.pages))
            val outcome =
                try {
                    generateChunk(client, request, chunk, known)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ChunkOutcome.Failed(e.toAiError().forChunk(chunk))
                }
            when (outcome) {
                is ChunkOutcome.Failed -> {
                    emit(GenerationEvent.ChunkFailed(index, outcome.error))
                    return
                }

                ChunkOutcome.Declined -> {
                    emit(GenerationEvent.ChunkSkipped(index, chunk.pages))
                }

                is ChunkOutcome.Cards -> {
                    val room = MAX_GENERATED_CARDS - known.size
                    val cards = outcome.cards.cards.take(room)
                    known += cards
                    emit(GenerationEvent.ChunkDone(index, cards, outcome.cards.rejected, outcome.cards.duplicates, outcome.incomplete))
                    if (outcome.cards.cards.size >= room) {
                        emit(GenerationEvent.Finished(limitReached = true))
                        return
                    }
                }
            }
        }
        emit(GenerationEvent.Finished())
    }

    /** A 404 for a request with an uploaded document means the file is gone (expired), not the model. */
    private fun AiError.forChunk(chunk: Chunk): AiError =
        if (this == AiError.ModelUnavailable && chunk is Chunk.Pages) AiError.DocumentUnavailable else this

    /**
     * One chunk. A truncated answer is retried once in smaller parts ([Chunk.halves]); a part that is truncated or
     * refused again is left out and marks the chunk incomplete, and without any cards the chunk counts as skipped.
     */
    private suspend fun generateChunk(
        client: AnthropicClient,
        request: GenerationRequest,
        chunk: Chunk,
        known: List<Card>,
    ): ChunkOutcome =
        when (val answer = blocking { ask(client, request, chunk) }) {
            Answer.Refused -> {
                ChunkOutcome.Declined
            }

            is Answer.Json -> {
                read(answer.json, request, known)?.let { ChunkOutcome.Cards(it, incomplete = false) }
                    ?: ChunkOutcome.Failed(AiError.EmptyAnswer)
            }

            Answer.Truncated -> {
                val halves = chunk.halves()
                var result = GeneratedCards(emptyList(), 0, 0)
                var incomplete = false
                for (half in halves) {
                    val json = (blocking { ask(client, request, half) } as? Answer.Json)?.json
                    val cards = json?.let { read(it, request, known + result.cards) }
                    if (cards == null) {
                        incomplete = true
                    } else {
                        result =
                            GeneratedCards(
                                result.cards + cards.cards,
                                result.rejected + cards.rejected,
                                result.duplicates + cards.duplicates,
                            )
                    }
                }
                if ((incomplete || halves.isEmpty()) &&
                    result.cards.isEmpty()
                ) {
                    ChunkOutcome.Declined
                } else {
                    ChunkOutcome.Cards(result, incomplete)
                }
            }
        }

    private fun read(
        json: String,
        request: GenerationRequest,
        known: List<Card>,
    ): GeneratedCards? = readGeneratedCards(json, request.deckId, known)

    /** Sends one chunk request (streamed: large `max_tokens` need streaming) and reads the whole answer. */
    private fun ask(
        client: AnthropicClient,
        request: GenerationRequest,
        chunk: Chunk,
    ): Answer {
        val accumulator = BetaMessageAccumulator.create()
        client
            .beta()
            .messages()
            .createStreaming(params(request, chunk))
            .use { stream -> stream.stream().forEach { accumulator.accumulate(it) } }
        val message = accumulator.message()
        return when (message.stopReason().orElse(null)) {
            BetaStopReason.REFUSAL -> {
                Answer.Refused
            }

            BetaStopReason.MAX_TOKENS, BetaStopReason.MODEL_CONTEXT_WINDOW_EXCEEDED -> {
                Answer.Truncated
            }

            else -> {
                Answer.Json(
                    message
                        .content()
                        .mapNotNull { it.text().orElse(null)?.text() }
                        .joinToString(""),
                )
            }
        }
    }

    private fun params(
        request: GenerationRequest,
        chunk: Chunk,
    ): MessageCreateParams =
        MessageCreateParams
            .builder()
            .model(request.model.modelId)
            .maxTokens(MAX_OUTPUT_TOKENS)
            .system(GeneratorPrompt.SYSTEM)
            .outputConfig(
                BetaOutputConfig
                    .builder()
                    .effort(BetaOutputConfig.Effort.MEDIUM)
                    .format(
                        BetaJsonOutputFormat
                            .builder()
                            .schema(
                                BetaJsonOutputFormat.Schema
                                    .builder()
                                    .putAllAdditionalProperties(GeneratorPrompt.SCHEMA)
                                    .build(),
                            ).build(),
                    ).build(),
            ).apply {
                if (request.model.hasServerFallback) {
                    addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                    fallbacksDefault()
                }
            }.addUserMessageOfContentBlockParams(chunk.blocks())
            .build()

    private fun upload(
        client: AnthropicClient,
        source: GenerationSource.Pdf,
    ): String {
        // The private copy's random name is sent, never the user's file name.
        val params =
            FileUploadParams
                .builder()
                .file(source.file.toPath())
                .expiresInSeconds(UPLOAD_EXPIRY_SECONDS)
                .build()
        // No automatic retry: a retried upload whose first attempt did arrive would leave a file nobody knows of.
        return client
            .withOptions { it.maxRetries(0) }
            .files()
            .upload(params)
            .id()
    }

    /** Deletes [fileId] and forgets it; on failure it stays recorded for the next run. */
    private suspend fun delete(
        client: AnthropicClient,
        fileId: String,
    ) {
        val deleted =
            try {
                blocking { client.files().delete(fileId) }
                true
            } catch (_: NotFoundException) {
                true
            } catch (_: Exception) {
                false
            }
        if (deleted) runCatchingStore { pendingUploads.remove(fileId) }
    }

    private suspend fun deleteLeftovers(client: AnthropicClient) {
        runCatchingStore { pendingUploads.all() }?.forEach { delete(client, it) }
    }

    /** The store failing must not stop a run; a leftover id then stays (or is not deleted this time). */
    private suspend fun <T> runCatchingStore(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private suspend fun <T> blocking(block: () -> T): T = runInterruptible(io, block)

    /** Uploads are recorded right after the upload returns, before anything else can fail. */
    private suspend fun recordUpload(fileId: String) = runCatchingStore { pendingUploads.add(fileId) }

    private sealed interface Chunk {
        val pages: IntRange?

        fun blocks(): List<BetaContentBlockParam>

        /**
         * The chunk split for a retry after a truncated answer: two page ranges (none for a single page), or text
         * parts of at most half the length (usually two, more if no good split point is found).
         */
        fun halves(): List<Chunk>

        data class Pages(
            val fileId: String,
            override val pages: IntRange,
        ) : Chunk {
            override fun blocks() =
                listOf(
                    BetaContentBlockParam.ofDocument(
                        BetaRequestDocumentBlock
                            .builder()
                            .fileSource(fileId)
                            // System prompt and document form the identical prefix of every chunk request. One
                            // hour: a chunk of 20 pages can take longer than the 5-minute cache would live.
                            .cacheControl(BetaCacheControlEphemeral.builder().ttl(BetaCacheControlEphemeral.Ttl.TTL_1H).build())
                            .build(),
                    ),
                    text(GeneratorPrompt.pdfInstruction(pages)),
                )

            override fun halves(): List<Chunk> {
                if (pages.first == pages.last) return emptyList()
                val middle = pages.first + (pages.last - pages.first) / 2
                return listOf(copy(pages = pages.first..middle), copy(pages = middle + 1..pages.last))
            }
        }

        data class Text(
            val text: String,
        ) : Chunk {
            override val pages: IntRange? get() = null

            override fun blocks() = listOf(text(GeneratorPrompt.textBlock(text)), text(GeneratorPrompt.TEXT_INSTRUCTION))

            override fun halves(): List<Chunk> =
                chunkText(
                    text,
                    maxChars = text.length / 2 + 1,
                    maxChunks = Int.MAX_VALUE,
                ).orEmpty().map(::Text)
        }
    }

    private sealed interface Answer {
        data class Json(
            val json: String,
        ) : Answer

        data object Truncated : Answer

        data object Refused : Answer
    }

    private sealed interface ChunkOutcome {
        data class Cards(
            val cards: GeneratedCards,
            val incomplete: Boolean,
        ) : ChunkOutcome

        data object Declined : ChunkOutcome

        data class Failed(
            val error: AiError,
        ) : ChunkOutcome
    }

    companion object {
        /** Room for the cards of 20 pages plus thinking; streaming is required for this size. */
        const val MAX_OUTPUT_TOKENS = 32_000L

        /** A safety net if deleting fails and the app is never run again: the file expires after a day. */
        const val UPLOAD_EXPIRY_SECONDS = 24 * 60 * 60L
    }
}

private fun text(text: String): BetaContentBlockParam = BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(text).build())
