package de.vikueb.dlrglernen.domain.repository

import de.vikueb.dlrglernen.domain.fsrs.ReviewResult
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.session.StudyItem

interface ReviewRepository {
    /** The active cards of a deck in deck order, each with its review state (null for new cards). */
    suspend fun studyItems(deckId: DeckId): List<StudyItem>

    /** Stores the new state of the reviewed card and appends the review log, in one transaction. */
    suspend fun saveReview(
        deckId: DeckId,
        cardId: CardId,
        result: ReviewResult,
    )
}
