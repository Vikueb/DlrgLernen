package de.vikueb.dlrglernen.domain.bundled

import de.vikueb.dlrglernen.domain.merge.MergeResult
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.DeckSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.Instant

/** In-memory [DeckRepository] without review progress; counts its writes. */
class FakeDeckRepository(
    vararg decks: Deck,
) : DeckRepository {
    private val decks = MutableStateFlow(decks.associateBy { it.id })
    var writes = 0
        private set

    override fun observeSummaries(now: Instant): Flow<List<DeckSummary>> =
        decks.map { all ->
            all.values.map {
                DeckSummary(
                    it.id,
                    it.title,
                    it.description,
                    it.origin,
                    it.version,
                    it.activeCards.size,
                    it.activeCards.size,
                    0,
                )
            }
        }

    override suspend fun deck(id: DeckId): Deck? = decks.value[id]

    override suspend fun create(deck: Deck) {
        check(deck.id !in decks.value) { "deck exists" }
        store(deck)
    }

    override suspend fun applyMerge(
        deckId: DeckId,
        result: MergeResult,
    ) {
        check(deckId in decks.value) { "deck missing" }
        store(result.deck)
    }

    override suspend fun delete(id: DeckId) {
        writes++
        decks.value -= id
    }

    private fun store(deck: Deck) {
        writes++
        decks.value += deck.id to deck
    }
}
