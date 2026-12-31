package de.vikueb.dlrglernen.domain.repository

import de.vikueb.dlrglernen.domain.fsrs.ReviewResult
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.session.DailyCounts
import de.vikueb.dlrglernen.domain.session.StudyItem
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

interface ReviewRepository {
    /** The active cards of a deck in deck order, each with its review state (null for new cards). */
    suspend fun studyItems(deckId: DeckId): List<StudyItem>

    /**
     * The scheduling state of every active card per deck (null for new cards), without card content; decks without
     * active cards are missing. Emits again after every change.
     */
    fun observeSchedules(): Flow<Map<DeckId, List<ReviewState?>>>

    /** Stores the new state of the reviewed card and appends the review log, in one transaction. */
    suspend fun saveReview(
        deckId: DeckId,
        cardId: CardId,
        result: ReviewResult,
    )

    /**
     * Takes back the latest review of the card, in one transaction: removes its log and restores the state
     * [previous] to it (null: the card is new again).
     */
    suspend fun undoLastReview(
        deckId: DeckId,
        cardId: CardId,
        previous: ReviewState?,
    )

    /**
     * What was studied in [deckId] since [since], for the daily limits: first reviews of new cards count as new
     * cards, reviews of cards in the REVIEW phase as reviews. (Re)learning step repeats count for neither, because
     * `planStudySession` exempts step cards from the daily limits.
     */
    suspend fun studiedSince(
        deckId: DeckId,
        since: Instant,
    ): DailyCounts

    /** All reviews since [since], oldest first, also of cards and decks deleted since; for statistics and streaks. */
    suspend fun reviewLogs(since: Instant): List<ReviewLog>

    /** The calendar days in [zone] with at least one review, over all logs (also of deleted cards); for streaks. */
    suspend fun reviewDays(zone: ZoneId): Set<LocalDate>
}
