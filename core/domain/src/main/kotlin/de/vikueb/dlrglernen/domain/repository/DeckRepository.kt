package de.vikueb.dlrglernen.domain.repository

import de.vikueb.dlrglernen.domain.merge.MergeResult
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

interface DeckRepository {
    /** All decks, ordered by title (German collation). */
    fun observeSummaries(): Flow<List<DeckSummary>>

    /** The stored deck with all its cards (including archived ones) in deck order, or null. */
    suspend fun deck(id: DeckId): Deck?

    /** Stores a new deck; fails if a deck with the same id exists. */
    suspend fun create(deck: Deck)

    /**
     * Persists [result], computed by `mergeDeck` from the stored deck `result.deck.id`, in one transaction. The
     * changes are authoritative; the deck's title, description and version come from `result.deck`. Updated,
     * unchanged and archived cards keep their review progress and chat; removed cards lose them (the review history
     * stays).
     */
    suspend fun applyMerge(result: MergeResult)

    /**
     * Reads the stored deck, merges it with [merge] and applies the result, all in one transaction. Returns the
     * applied result, or null if the deck is not stored or [merge] returned null (nothing to do).
     */
    suspend fun update(
        id: DeckId,
        merge: (Deck) -> MergeResult?,
    ): MergeResult?

    /**
     * Renames the user's deck without touching anything else; [title] must be a valid
     * [de.vikueb.dlrglernen.domain.model.TextField.TITLE]. Fails if no user deck has this id (bundled decks change
     * only with their assets).
     */
    suspend fun rename(
        id: DeckId,
        title: String,
    )

    /** Files the user's deck under [category] without touching anything else; fails like [rename]. */
    suspend fun changeCategory(
        id: DeckId,
        category: DeckCategory,
    )

    /**
     * Deletes the deck, own or bundled, with its cards, review progress and chats (the review history stays); fails
     * if there is no such deck. A bundled deck can be added again from the catalog, starting fresh.
     */
    suspend fun delete(id: DeckId)
}

/** The deck [id] as listed now, or null if it is not stored or [id] is null (an invalid route id). */
suspend fun DeckRepository.summary(id: DeckId?): DeckSummary? = id?.let { wanted -> observeSummaries().first().find { it.id == wanted } }
