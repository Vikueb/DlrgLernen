package de.vikueb.dlrglernen.domain.bundled

import de.vikueb.dlrglernen.domain.merge.MergeResult
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory [DeckRepository] without review progress; counts its writes. [failingDeck] cannot be read. */
class FakeDeckRepository(
    vararg decks: Deck,
) : DeckRepository {
    private val decks = MutableStateFlow(decks.associateBy { it.id })
    var writes = 0
        private set
    var failingDeck: DeckId? = null

    override fun observeSummaries(): Flow<List<DeckSummary>> =
        decks.map { all ->
            all.values.map {
                DeckSummary(
                    it.id,
                    it.title,
                    it.description,
                    it.origin,
                    it.version,
                    it.activeCards.size,
                    it.category,
                    it.passPercent,
                )
            }
        }

    override suspend fun deck(id: DeckId): Deck? {
        check(id != failingDeck) { "storage failure" }
        return decks.value[id]
    }

    override suspend fun create(deck: Deck) {
        check(deck.id !in decks.value) { "deck exists" }
        store(deck)
    }

    override suspend fun applyMerge(result: MergeResult) {
        check(result.deck.id in decks.value) { "deck missing" }
        store(result.deck)
    }

    override suspend fun update(
        id: DeckId,
        merge: (Deck) -> MergeResult?,
    ): MergeResult? = deck(id)?.let(merge)?.also { applyMerge(it) }

    override suspend fun rename(
        id: DeckId,
        title: String,
    ) = store(userDeck(id).copy(title = title))

    override suspend fun changeCategory(
        id: DeckId,
        category: DeckCategory,
    ) = store(userDeck(id).copy(category = category))

    override suspend fun delete(id: DeckId) {
        checkNotNull(decks.value[id]) { "no deck" }
        writes++
        decks.value -= id
    }

    private fun userDeck(id: DeckId) = checkNotNull(decks.value[id]?.takeIf { it.origin == Deck.Origin.USER }) { "no user deck" }

    private fun store(deck: Deck) {
        writes++
        decks.value += deck.id to deck
    }
}
