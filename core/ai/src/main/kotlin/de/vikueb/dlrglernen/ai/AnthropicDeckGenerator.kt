package de.vikueb.dlrglernen.ai

import com.anthropic.client.AnthropicClient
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
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.DeckGenerator
import de.vikueb.dlrglernen.domain.generation.GenerationEvent
import de.vikueb.dlrglernen.domain.generation.GenerationRequest
import de.vikueb.dlrglernen.domain.generation.GenerationSource
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runInterruptible

/**
 * [DeckGenerator] on the Anthropic Messages API, running the shared [runGeneration]. A PDF is uploaded once with the
 * Files API (with an expiry as a safety net) and referenced by every chunk request as a cached document, together with
 * the chunk's page range; [uploads] records and deletes it. Text is sent chunk by chunk as an escaped data block.
 * Blocking SDK calls run on [io] and are interrupted on cancellation.
 */
internal class AnthropicDeckGenerator(
    private val secretStore: SecretStore,
    private val clients: AnthropicClients,
    private val uploads: AnthropicUploads,
    private val io: CoroutineDispatcher,
    private val retry: TransientRetry = TransientRetry(),
) : DeckGenerator {
    override fun generate(request: GenerationRequest): Flow<GenerationEvent> =
        flow {
            val key = secretStore.keyOrNull(AiProvider.ANTHROPIC) ?: return@flow emit(GenerationEvent.Failed(AiError.MissingKey))
            val client = clients.create(key)
            try {
                uploads.deleteLeftovers(client)
                runGeneration(request, Backend(client, request), retry)
            } finally {
                client.close()
            }
        }

    private inner class Backend(
        private val client: AnthropicClient,
        private val request: GenerationRequest,
    ) : GenerationBackend {
        override suspend fun upload(pdf: GenerationSource.Pdf): String {
            // The private copy's random name is sent, never the user's file name.
            val params =
                FileUploadParams
                    .builder()
                    .file(pdf.file.toPath())
                    .expiresInSeconds(UPLOAD_EXPIRY_SECONDS)
                    .build()
            // No automatic retry: a retried upload whose first attempt did arrive would leave a file nobody knows of.
            return blocking {
                client
                    .withOptions { it.maxRetries(0) }
                    .files()
                    .upload(params)
                    .id()
            }
        }

        override suspend fun record(fileId: String) {
            uploads.record(fileId)
        }

        override suspend fun delete(fileId: String) = uploads.delete(client, fileId)

        override suspend fun ask(
            chunk: GenerationChunk,
            fileId: String?,
        ): ChunkAnswer = blocking { ask(params(chunk.blocks(fileId))) }

        override fun errorOf(e: Exception): AiError = e.toAiError()

        /** Sends one chunk request (streamed: large `max_tokens` need streaming) and reads the whole answer. */
        private fun ask(params: MessageCreateParams): ChunkAnswer {
            val accumulator = BetaMessageAccumulator.create()
            client
                .beta()
                .messages()
                .createStreaming(params)
                .use { stream -> stream.stream().forEach { accumulator.accumulate(it) } }
            val message = accumulator.message()
            return when (message.stopReason().orElse(null)) {
                BetaStopReason.REFUSAL -> {
                    ChunkAnswer.Refused
                }

                // The last one: a 200 whose output never matched the schema (5.6 models), possibly cut-off JSON.
                BetaStopReason.MAX_TOKENS,
                BetaStopReason.MODEL_CONTEXT_WINDOW_EXCEEDED,
                BetaStopReason.SCHEMA_ENFORCEMENT_FAILED,
                -> {
                    ChunkAnswer.Truncated
                }

                else -> {
                    ChunkAnswer.Json(
                        message
                            .content()
                            .mapNotNull { it.text().orElse(null)?.text() }
                            .joinToString(""),
                    )
                }
            }
        }

        private fun params(blocks: List<BetaContentBlockParam>): MessageCreateParams =
            MessageCreateParams
                .builder()
                .model(request.selection.model.modelId)
                .maxTokens(GENERATION_MAX_OUTPUT_TOKENS)
                .system(GeneratorPrompt.system(request.cardMix))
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
                    if (request.selection.model.hasServerFallback) {
                        addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                        fallbacksDefault()
                    }
                }.addUserMessageOfContentBlockParams(blocks)
                .build()
    }

    private suspend fun <T> blocking(block: () -> T): T = runInterruptible(io, block)

    companion object {
        /** A safety net if deleting fails and the app is never run again: the file expires after a day. */
        const val UPLOAD_EXPIRY_SECONDS = 24 * 60 * 60L
    }
}

/** The content blocks of a chunk; a page range refers to the uploaded [fileId]. */
private fun GenerationChunk.blocks(fileId: String?): List<BetaContentBlockParam> =
    when (this) {
        is GenerationChunk.Pages -> {
            listOf(
                BetaContentBlockParam.ofDocument(
                    BetaRequestDocumentBlock
                        .builder()
                        .fileSource(checkNotNull(fileId))
                        // System prompt and document form the identical prefix of every chunk request. One hour: a
                        // chunk of 20 pages can take longer than the 5-minute cache would live.
                        .cacheControl(BetaCacheControlEphemeral.builder().ttl(BetaCacheControlEphemeral.Ttl.TTL_1H).build())
                        .build(),
                ),
                text(GeneratorPrompt.pdfInstruction(pages)),
            )
        }

        is GenerationChunk.Text -> {
            listOf(text(GeneratorPrompt.textBlock(text)), text(GeneratorPrompt.TEXT_INSTRUCTION))
        }
    }

private fun text(text: String): BetaContentBlockParam = BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(text).build())
