package de.vikueb.dlrglernen.data.repository

import de.vikueb.dlrglernen.data.db.DatabaseAccess
import de.vikueb.dlrglernen.data.db.DlrgDatabase
import de.vikueb.dlrglernen.domain.merge.CardChange
import de.vikueb.dlrglernen.domain.merge.MergeResult
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.TextField
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.Collator
import java.util.Locale
import javax.inject.Inject

internal class RoomDeckRepository
    @Inject
    constructor(
        private val db: DatabaseAccess,
    ) : DeckRepository {
        override fun observeSummaries(): Flow<List<DeckSummary>> =
            db.observe { deckDao().observeSummaries() }.map { rows ->
                val collator = Collator.getInstance(Locale.GERMAN)
                rows.map { it.toDomain() }.sortedWith(compareBy(collator) { it: DeckSummary -> it.title }.thenBy { it.id.value })
            }

        override suspend fun deck(id: DeckId): Deck? = db.transaction { load(id) }

        override suspend fun create(deck: Deck) =
            db.transaction {
                deckDao().insert(deck.toEntity())
                deckDao().insertCards(deck.cards.mapIndexed { position, card -> card.toEntity(deck.id, position) })
            }

        override suspend fun applyMerge(result: MergeResult) = db.transaction { apply(result) }

        override suspend fun update(
            id: DeckId,
            merge: (Deck) -> MergeResult?,
        ): MergeResult? = db.transaction { load(id)?.let(merge)?.also { apply(it) } }

        override suspend fun rename(
            id: DeckId,
            title: String,
        ) {
            TextField.TITLE.violation(title)?.let { throw IllegalArgumentException("title ${it.message}") }
            checkUserDeck(db.read { deckDao().renameUserDeck(id.value, title) })
        }

        override suspend fun changeCategory(
            id: DeckId,
            category: DeckCategory,
        ) = checkUserDeck(db.read { deckDao().changeUserDeckCategory(id.value, category) })

        override suspend fun delete(id: DeckId) = check(db.read { deckDao().deleteDeck(id.value) } == 1) { "no deck with this id" }

        private fun checkUserDeck(changedRows: Int) = check(changedRows == 1) { "no user deck with this id" }

        private suspend fun DlrgDatabase.load(id: DeckId): Deck? =
            deckDao().deck(id.value)?.toDomain(deckDao().cards(id.value).map { it.toDomain() })

        /** Deletes removed rows, then writes only rows whose content, archived flag or position changed. */
        private suspend fun DlrgDatabase.apply(result: MergeResult) {
            val dao = deckDao()
            val deckId = result.deck.id
            check(dao.update(result.deck.toEntity()) == 1) { "the deck to merge into is not stored" }
            val stored = dao.cardRows(deckId.value).associateBy { it.cardId }

            fun rowOf(card: Card) = checkNotNull(stored[card.id.value]) { "a merged card is not stored in the deck" }
            val writes =
                result.changes
                    .mapNotNull { change -> change.result?.let { change to it } }
                    .mapIndexedNotNull { position, (change, card) ->
                        val row = change.previous?.let(::rowOf)
                        when {
                            row == null -> card.toEntity(deckId, position)
                            change is CardChange.Unchanged && row.position == position -> null
                            else -> card.toEntity(deckId, position, row.rowId)
                        }
                    }
            val (inserts, updates) = writes.partition { it.rowId == NEW_ROW }
            dao.deleteCards(result.changes.filterIsInstance<CardChange.Removed>().map { rowOf(it.previous) })
            dao.updateCards(updates)
            dao.insertCards(inserts)
        }
    }
