package de.vikueb.dlrglernen.domain.repository

import de.vikueb.dlrglernen.domain.merge.MergeResult
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Overview of a stored deck without its cards. Counts cover active (non-archived) cards only. */
data class DeckSummary(
    val id: DeckId,
    val title: String,
    val description: String,
    val origin: Deck.Origin,
    val version: Int,
    val cardCount: Int,
    val newCount: Int,
    val dueCount: Int,
)

interface DeckRepository {
    /** All decks ordered by title; [DeckSummary.dueCount] counts cards due at [now]. */
    fun observeSummaries(now: Instant): Flow<List<DeckSummary>>

    /** The stored deck with all its cards (including archived ones) in deck order, or null. */
    suspend fun deck(id: DeckId): Deck?

    /** Stores a new deck; fails if a deck with the same id exists. */
    suspend fun create(deck: Deck)

    /**
     * Persists [result], computed by `mergeDeck` from the stored deck [deckId], in one transaction. The deck's
     * title, description and version are taken from `result.deck`. Updated, unchanged and archived cards keep
     * their review progress and chat; removed cards are deleted with it.
     */
    suspend fun applyMerge(
        deckId: DeckId,
        result: MergeResult,
    )

    /** Deletes the deck with its cards, review progress and chats. */
    suspend fun delete(id: DeckId)
}
