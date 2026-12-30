package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.generation.GeneratedCards
import de.vikueb.dlrglernen.domain.generation.GenerationEvent
import de.vikueb.dlrglernen.domain.generation.GenerationRequest
import de.vikueb.dlrglernen.domain.generation.GenerationSource
import de.vikueb.dlrglernen.domain.generation.MAX_GENERATED_CARDS
import de.vikueb.dlrglernen.domain.generation.chunkText
import de.vikueb.dlrglernen.domain.generation.pdfChunks
import de.vikueb.dlrglernen.domain.generation.readGeneratedCards
import de.vikueb.dlrglernen.domain.model.Card
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.withContext
import java.time.Duration
import kotlin.random.Random

/** The part of the document one request generates cards from, provider-neutral. */
internal sealed interface GenerationChunk {
    /** The chunk's PDF pages; null for text. */
    val pages: IntRange?

    /**
     * The chunk split for a retry after a truncated answer: two page ranges (none for a single page), or text parts
     * of at most half the length (usually two, more if no good split point is found).
     */
    fun halves(): List<GenerationChunk>

    data class Pages(
        override val pages: IntRange,
    ) : GenerationChunk {
        override fun halves(): List<GenerationChunk> {
            if (pages.first == pages.last) return emptyList()
            val middle = pages.first + (pages.last - pages.first) / 2
            return listOf(Pages(pages.first..middle), Pages(middle + 1..pages.last))
        }
    }

    data class Text(
        val text: String,
    ) : GenerationChunk {
        override val pages: IntRange? get() = null

        override fun halves(): List<GenerationChunk> =
            chunkText(text, maxChars = text.length / 2 + 1, maxChunks = Int.MAX_VALUE).orEmpty().map(::Text)
    }
}

/** How a provider answered one chunk request. */
internal sealed interface ChunkAnswer {
    data class Json(
        val json: String,
    ) : ChunkAnswer

    /** Cut off at the output limit or not matching the card schema: the JSON may be incomplete, so it is not read. */
    data object Truncated : ChunkAnswer

    /** Declined by the provider's safety filters. */
    data object Refused : ChunkAnswer
}

/**
 * What a provider contributes to a run: uploading, recording and deleting a PDF, and one chunk request. Everything
 * else (chunks, halving, validation, the card limit, the upload's lifecycle) is shared in [runGeneration]. Failures
 * are thrown and mapped with [errorOf].
 */
internal interface GenerationBackend {
    /** Prepares the upload of [pdf] without creating a file yet (cancellable); by default nothing is needed. */
    suspend fun beginUpload(pdf: GenerationSource.Pdf) = Unit

    /** Uploads [pdf] and returns its id. Called without cancellation: the id must reach [delete]. */
    suspend fun upload(pdf: GenerationSource.Pdf): String

    /** Notes [fileId] for a later clean-up, right after the upload; never throws. */
    suspend fun record(fileId: String)

    /** Waits until [fileId] can be used (cancellable); by default it can at once. */
    suspend fun prepare(fileId: String) = Unit

    /** Deletes [fileId] at the provider (and forgets it if that worked); never throws. */
    suspend fun delete(fileId: String)

    /** Sends one chunk; [fileId] is the uploaded PDF for [GenerationChunk.Pages]. */
    suspend fun ask(
        chunk: GenerationChunk,
        fileId: String?,
    ): ChunkAnswer

    fun errorOf(e: Exception): AiError
}

/**
 * Runs [request] with [backend]: a PDF is uploaded once (not cancellable, so its id always reaches the deletion),
 * recorded, used by every chunk and deleted when the run ends in any way; text is sent chunk by chunk. Chunks run one
 * after another (cache hits, rate limits) from [GenerationRequest.firstChunk] on. A transient error is retried as
 * [retry] allows; the first chunk that still fails ends the run.
 */
internal suspend fun FlowCollector<GenerationEvent>.runGeneration(
    request: GenerationRequest,
    backend: GenerationBackend,
    retry: TransientRetry,
) {
    when (val source = request.source) {
        is GenerationSource.Text -> {
            val parts = chunkText(source.text)
            if (parts == null) {
                emit(GenerationEvent.Failed(AiError.RequestTooLarge))
            } else {
                generateChunks(request, parts.map(GenerationChunk::Text), backend, retry, fileId = null)
            }
        }

        is GenerationSource.Pdf -> {
            generatePdf(request, source, backend, retry)
        }
    }
}

private suspend fun FlowCollector<GenerationEvent>.generatePdf(
    request: GenerationRequest,
    source: GenerationSource.Pdf,
    backend: GenerationBackend,
    retry: TransientRetry,
) {
    emit(GenerationEvent.Uploading)
    val fileId =
        try {
            backend.beginUpload(source)
            // Cancelling therefore waits for the upload's answer (bounded by the client's timeouts).
            withContext(NonCancellable) { backend.upload(source) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(GenerationEvent.Failed(backend.errorOf(e)))
            return
        }
    try {
        withContext(NonCancellable) { backend.record(fileId) }
        currentCoroutineContext().ensureActive()
        val ready =
            try {
                backend.prepare(fileId)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                backend.errorOf(e)
            }
        if (ready != null) {
            emit(GenerationEvent.Failed(ready))
        } else {
            generateChunks(request, pdfChunks(source.pageCount).map(GenerationChunk::Pages), backend, retry, fileId)
        }
    } finally {
        withContext(NonCancellable) { backend.delete(fileId) }
    }
}

private suspend fun FlowCollector<GenerationEvent>.generateChunks(
    request: GenerationRequest,
    chunks: List<GenerationChunk>,
    backend: GenerationBackend,
    retry: TransientRetry,
    fileId: String?,
) {
    val known = request.known.toMutableList()
    for (index in request.firstChunk until chunks.size) {
        val chunk = chunks[index]
        emit(GenerationEvent.ChunkStarted(index, chunks.size, chunk.pages))
        val outcome =
            try {
                generateChunk(request, chunk, known) { part ->
                    askRetrying({ backend.ask(part, fileId) }, retry, { backend.errorOf(it).forChunk(chunk) }) { error, wait ->
                        emit(GenerationEvent.ChunkRetrying(index, error, wait))
                        delay(wait.toMillis())
                        emit(GenerationEvent.ChunkStarted(index, chunks.size, chunk.pages))
                    }
                }
            } catch (e: ChunkFailure) {
                ChunkOutcome.Failed(e.error)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ChunkOutcome.Failed(backend.errorOf(e).forChunk(chunk))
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
private fun AiError.forChunk(chunk: GenerationChunk): AiError =
    if (this == AiError.ModelUnavailable && chunk is GenerationChunk.Pages) AiError.DocumentUnavailable else this

/**
 * Asks once, and again after a transient error (§5.10) as [retry] allows, after [waiting] for it. Only this request is
 * repeated, not the answers of its chunk before it (each was paid for, e.g. a truncated one). An interrupted answer
 * ([AiError.Offline]) is retried as well: its tokens are paid either way, and a manual retry would cost the same.
 * Out of attempts, the chunk fails ([ChunkFailure]).
 */
private suspend fun askRetrying(
    ask: suspend () -> ChunkAnswer,
    retry: TransientRetry,
    errorOf: (Exception) -> AiError,
    waiting: suspend (AiError, Duration) -> Unit,
): ChunkAnswer {
    var attempt = 0
    while (true) {
        val error =
            try {
                return ask()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorOf(e)
            }
        waiting(error, retry.waitBefore(attempt++, error) ?: throw ChunkFailure(error))
    }
}

/** A request of the chunk failed for good. */
private class ChunkFailure(
    val error: AiError,
) : Exception()

/**
 * One chunk. A truncated answer is retried once in smaller parts ([GenerationChunk.halves]); a part that is truncated
 * or refused again is left out and marks the chunk incomplete, and without any cards the chunk counts as skipped.
 */
private suspend fun generateChunk(
    request: GenerationRequest,
    chunk: GenerationChunk,
    known: List<Card>,
    ask: suspend (GenerationChunk) -> ChunkAnswer,
): ChunkOutcome =
    when (val answer = ask(chunk)) {
        ChunkAnswer.Refused -> {
            ChunkOutcome.Declined
        }

        is ChunkAnswer.Json -> {
            readGeneratedCards(answer.json, request.deckId, known)?.let { ChunkOutcome.Cards(it, incomplete = false) }
                ?: ChunkOutcome.Failed(AiError.EmptyAnswer)
        }

        ChunkAnswer.Truncated -> {
            val halves = chunk.halves()
            var result = GeneratedCards(emptyList(), 0, 0)
            var incomplete = false
            for (half in halves) {
                val json = (ask(half) as? ChunkAnswer.Json)?.json
                val cards = json?.let { readGeneratedCards(it, request.deckId, known + result.cards) }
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
            if ((incomplete || halves.isEmpty()) && result.cards.isEmpty()) {
                ChunkOutcome.Declined
            } else {
                ChunkOutcome.Cards(result, incomplete)
            }
        }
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

/**
 * Automatic retries of a request after a transient error (docs/design/phase5b-providers.md §5.10): the free tiers'
 * per-minute limits are hit by every longer document, and waiting a little is all it takes. At most [attempts] per
 * request, after the server's hint or [backoff]; a hint longer than [maxWait] pauses the run instead. [jitter] keeps
 * devices from retrying in step.
 */
internal class TransientRetry(
    private val attempts: Int = 3,
    private val backoff: List<Duration> = listOf(Duration.ofSeconds(5), Duration.ofSeconds(10), Duration.ofSeconds(20)),
    private val maxWait: Duration = Duration.ofSeconds(60),
    private val jitter: () -> Duration = { Duration.ofMillis(Random.nextLong(MAX_JITTER_MILLIS + 1)) },
) {
    /** How long to wait before automatic retry [attempt] (0-based) after [error]; null if the run should pause. */
    fun waitBefore(
        attempt: Int,
        error: AiError,
    ): Duration? {
        if (!error.transient || attempt >= attempts) return null
        val hint = (error as? AiError.RateLimited)?.retryAfter
        if (hint != null && hint > maxWait) return null
        return (hint ?: backoff[minOf(attempt, backoff.lastIndex)]) + jitter()
    }

    companion object {
        private const val MAX_JITTER_MILLIS = 1_000L

        /** Never retries automatically (tests of a single request). */
        val NONE = TransientRetry(attempts = 0)
    }
}
