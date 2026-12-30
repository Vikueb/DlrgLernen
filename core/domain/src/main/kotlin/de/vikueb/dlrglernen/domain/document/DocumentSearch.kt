package de.vikueb.dlrglernen.domain.document

import de.vikueb.dlrglernen.domain.model.DeckId

/** Finds the passages of a deck's documents that fit a chat question. */
fun interface DocumentSearch {
    /** The [selectPassages] result for [query] over all documents of [deckId]; empty if it has none. */
    suspend fun search(
        deckId: DeckId,
        query: PassageQuery,
    ): List<SourcePassage>

    /** Frees what earlier searches keep in memory; the next [search] builds it again. */
    fun release() = Unit
}
