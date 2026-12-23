package de.vikueb.dlrglernen.domain.generation

import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.flow.Flow
import java.time.Duration
import java.time.Instant

/** The document of a [GenerationJob] as shown: a PDF of [pages] or a text of [chars]. */
data class JobDocument(
    val name: String,
    val pages: Int? = null,
    val chars: Int? = null,
)

/**
 * What a run made before [nextChunk] (0-based, the first chunk not done yet): its [cards], the dropped [rejected]
 * and [duplicates], the [skipped] page ranges and [skippedSections] the AI declined, and the 1-based [incomplete]
 * chunks.
 */
data class JobProgress(
    val nextChunk: Int = 0,
    val cards: List<Card> = emptyList(),
    val rejected: Int = 0,
    val duplicates: Int = 0,
    val skipped: List<IntRange> = emptyList(),
    val skippedSections: Int = 0,
    val incomplete: List<Int> = emptyList(),
)

/**
 * A card generation that can be continued after a failure or after the app was closed (F.13,
 * docs/design/phase5b-providers.md §5.10). Cards get ids from [deckId]; they go to a new deck named [title], or are
 * added to [existing] (named [existingTitle]). [chunks] is the run's number of chunks.
 */
data class GenerationJob(
    val deckId: DeckId,
    val title: String,
    val category: DeckCategory,
    val existing: DeckId?,
    val existingTitle: String?,
    val selection: AiSelection,
    val cardMix: CardMix,
    val document: JobDocument,
    val chunks: Int,
    val progress: JobProgress,
    val createdAt: Instant,
) {
    /** Every chunk is done: only the review is left. */
    val complete: Boolean get() = progress.nextChunk >= chunks

    /** The title the deck list shows. */
    val deckTitle: String get() = existingTitle ?: title

    companion object {
        /** A job older than this is dropped. */
        val MAX_AGE: Duration = Duration.ofDays(7)
    }
}

/** A stored job as the deck list offers it. */
data class JobSummary(
    val deckTitle: String,
    val nextChunk: Int,
    val chunks: Int,
    val cards: Int,
)

/**
 * The one resumable [GenerationJob] and its document, kept encrypted on the device. An expired job
 * ([GenerationJob.MAX_AGE]) or one whose document can no longer be read counts as none and is deleted.
 */
interface GenerationJobStore {
    /** The stored job, if any. */
    fun observe(): Flow<JobSummary?>

    suspend fun job(): GenerationJob?

    /** The document's bytes (a PDF, or text as UTF-8); null if there is no job or it cannot be read. */
    suspend fun document(): ByteArray?

    /** Stores [job] with [document], replacing any other job. */
    suspend fun start(
        job: GenerationJob,
        document: ByteArray,
    )

    /** Records the job's [progress]; its cards extend the stored ones. */
    suspend fun record(progress: JobProgress)

    /** Deletes the job and its document. */
    suspend fun discard()
}
