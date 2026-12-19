package de.vikueb.dlrglernen.data.repository

import androidx.room.withTransaction
import de.vikueb.dlrglernen.data.db.DlrgDatabase
import de.vikueb.dlrglernen.domain.merge.CardChange
import de.vikueb.dlrglernen.domain.merge.MergeResult
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.DeckSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject

internal class RoomDeckRepository
    @Inject
    constructor(
        private val db: DlrgDatabase,
    ) : DeckRepository {
        private val dao = db.deckDao()

        override fun observeSummaries(now: Instant): Flow<List<DeckSummary>> =
            dao.observeSummaries(now).map { rows -> rows.map { it.toDomain() } }

        override suspend fun deck(id: DeckId): Deck? =
            db.withTransaction {
                dao.deck(id.value)?.toDomain(dao.cards(id.value).map { it.toDomain() })
            }

        override suspend fun create(deck: Deck) =
            db.withTransaction {
                dao.insert(deck.toEntity())
                dao.insertCards(deck.cards.mapIndexed { position, card -> card.toEntity(deck.id, position) })
            }

        override suspend fun applyMerge(
            deckId: DeckId,
            result: MergeResult,
        ) {
            require(result.deck.id == deckId) { "the merge result belongs to another deck" }
            db.withTransaction {
                check(dao.update(result.deck.toEntity()) == 1) { "the deck to merge into is not stored" }
                val stored = dao.cardRowIds(deckId.value).associateBy { it.cardId }

                fun rowOf(card: Card) = checkNotNull(stored[card.id.value]) { "a merged card is not stored in the deck" }
                val cards =
                    result.changes
                        .mapNotNull { change -> change.result?.let { it to change.previous } }
                        .mapIndexed { position, (card, previous) ->
                            card.toEntity(
                                deckId,
                                position,
                                previous?.let { rowOf(it).rowId } ?: NEW_ROW,
                            )
                        }
                val (inserts, updates) = cards.partition { it.rowId == NEW_ROW }
                dao.deleteCards(result.changes.filterIsInstance<CardChange.Removed>().map { rowOf(it.previous) })
                dao.updateCards(updates)
                dao.insertCards(inserts)
            }
        }

        override suspend fun delete(id: DeckId) = dao.delete(id.value)
    }
