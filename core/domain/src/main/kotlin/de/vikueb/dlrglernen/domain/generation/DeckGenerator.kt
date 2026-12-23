package de.vikueb.dlrglernen.domain.generation

import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.time.Duration

/** The document cards are generated from. */
sealed interface GenerationSource {
    /** A PDF file in app-private storage; the generator reads it but does not delete it. */
    data class Pdf(
        val file: File,
        val pageCount: Int,
    ) : GenerationSource

    data class Text(
        val text: String,
    ) : GenerationSource
}

/**
 * One run of the generation with [selection]'s provider and model. Card ids are derived from [deckId] (the deck the cards will be saved to). [known] cards
 * are not generated again (by question); [firstChunk] continues a paused run at that chunk (0-based). [cardMix] is
 * asked for in every request of the run.
 */
data class GenerationRequest(
    val source: GenerationSource,
    val deckId: DeckId,
    val selection: AiSelection,
    val known: List<Card> = emptyList(),
    val firstChunk: Int = 0,
    val cardMix: CardMix = CardMix.DEFAULT,
)

/**
 * What a run emits, in order: [Uploading] (PDF only), then per chunk [ChunkStarted] followed by [ChunkDone] or
 * [ChunkSkipped] (or [ChunkRetrying] and a new [ChunkStarted] of the same chunk); it ends with [Finished], or with [ChunkFailed] (nothing follows: the run can be continued later at
 * that chunk) or [Failed] (before any chunk).
 */
sealed interface GenerationEvent {
    data object Uploading : GenerationEvent

    /** Chunk [index] (0-based) of [count] is being generated; [pages] are its PDF pages (null for text). */
    data class ChunkStarted(
        val index: Int,
        val count: Int,
        val pages: IntRange?,
    ) : GenerationEvent

    /**
     * Chunk [index] produced [cards]; [rejected] invalid and [duplicates] repeated cards were dropped. [incomplete] if
     * a part of the chunk was declined or too long even after halving it once.
     */
    data class ChunkDone(
        val index: Int,
        val cards: List<Card>,
        val rejected: Int,
        val duplicates: Int,
        val incomplete: Boolean = false,
    ) : GenerationEvent

    /** The model declined the chunk (e.g. a safety classifier); the run goes on. */
    data class ChunkSkipped(
        val index: Int,
        val pages: IntRange?,
    ) : GenerationEvent

    /**
     * Chunk [index] hit a transient [error] ([AiError.transient]); it is sent again after [wait], followed by a new
     * [ChunkStarted]. Nothing is uploaded again.
     */
    data class ChunkRetrying(
        val index: Int,
        val error: AiError,
        val wait: Duration,
    ) : GenerationEvent

    data class ChunkFailed(
        val index: Int,
        val error: AiError,
    ) : GenerationEvent

    /** The run could not start (e.g. no key, upload failed). */
    data class Failed(
        val error: AiError,
    ) : GenerationEvent

    /** All chunks are done, or [limitReached]: the run stopped at [MAX_GENERATED_CARDS] cards. */
    data class Finished(
        val limitReached: Boolean = false,
    ) : GenerationEvent
}

/** Cards of one run (with [GenerationRequest.known]), the card limit of a deck file. */
const val MAX_GENERATED_CARDS = 5_000

/**
 * Generates flashcards from a document with an AI model, provider-neutral. The flow is cold: nothing is sent before
 * it is collected, and cancelling the collection cancels the run (an uploaded document is still deleted). Errors are
 * emitted, never thrown. Cards are validated with [readGeneratedCards] and always have the provenance AI.
 */
fun interface DeckGenerator {
    fun generate(request: GenerationRequest): Flow<GenerationEvent>
}
