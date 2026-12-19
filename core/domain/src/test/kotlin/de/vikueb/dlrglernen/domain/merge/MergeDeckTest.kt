package de.vikueb.dlrglernen.domain.merge

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.merge.CardChange.Added
import de.vikueb.dlrglernen.domain.merge.CardChange.Archived
import de.vikueb.dlrglernen.domain.merge.CardChange.Removed
import de.vikueb.dlrglernen.domain.merge.CardChange.Unchanged
import de.vikueb.dlrglernen.domain.merge.CardChange.Updated
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import org.junit.Test

class MergeDeckTest {
    private val existingId = DeckId("san-a")
    private val importedId = DeckId("upload")

    private val keep = card(existingId, "1", "Was ist ein AED?", "Defibrillator")
    private val change = card(existingId, "2", "Wie tief drücken?", "4-5 cm")
    private val drop = card(existingId, "3", "Veraltete Frage?", "alt")
    private val adHoc = card(existingId, null, "Eigene Frage?", "eigene Antwort")
    private val existing = deck(existingId, version = 1, keep, change, drop, adHoc)

    private val keepImported = card(importedId, "1", "Was ist ein AED?", "Defibrillator")
    private val changeImported = card(importedId, "2", "Wie tief drücken?", "5-6 cm")
    private val adHocImported = card(importedId, null, "eigene frage", "eigene Antwort")
    private val fresh = card(importedId, "4", "Neue Frage?", "neu")
    private val imported = deck(importedId, version = 2, keepImported, changeImported, adHocImported, fresh)

    @Test
    fun extendAddsOnlyUnknownCardsAndLeavesExistingUntouched() {
        val result = mergeDeck(existing, imported, ImportStrategy.EXTEND)

        assertThat(result.deck.cards).containsExactly(keep, change, drop, adHoc, fresh.copy(deckId = existingId)).inOrder()
        assertThat(result.deck.version).isEqualTo(1)
        assertThat(result.summary).isEqualTo(MergeSummary(added = 1, unchanged = 4))
        assertThat(result.discardsProgress).isFalse()
    }

    @Test
    fun replaceSwapsTheDeckAndStatesThatProgressIsDiscarded() {
        val result = mergeDeck(existing, imported, ImportStrategy.REPLACE)

        assertThat(result.deck).isEqualTo(imported.copy(id = existingId, cards = imported.cards.map { it.copy(deckId = existingId) }))
        assertThat(result.summary).isEqualTo(MergeSummary(added = 4, removed = 4))
        assertThat(result.changes.filterIsInstance<Removed>().map { it.previous }).containsExactlyElementsIn(existing.cards)
        assertThat(result.discardsProgress).isTrue()
    }

    @Test
    fun updateUpdatesChangedCardsKeepsIdentityAddsNewAndArchivesMissing() {
        val result = mergeDeck(existing, imported, ImportStrategy.UPDATE)

        val updated = changeImported.copy(deckId = existingId)
        assertThat(result.changes)
            .containsExactly(
                Unchanged(keep),
                Updated(previous = change, result = updated),
                Updated(adHoc, adHocImported.copy(deckId = existingId)),
                Added(fresh.copy(deckId = existingId)),
                Archived(drop),
            ).inOrder()
        assertThat(result.deck.cards.last()).isEqualTo(drop.copy(archived = true))
        assertThat(result.deck.version).isEqualTo(2)
        assertThat(result.summary).isEqualTo(MergeSummary(added = 1, updated = 2, unchanged = 1, archived = 1))
        assertThat(result.discardsProgress).isFalse()
    }

    @Test
    fun updateAssignsImportedIdToCardMatchedByQuestionAndReactivatesArchivedCards() {
        val archived = card(existingId, null, "Frage?", "Antwort").copy(archived = true)
        val withId = card(importedId, "9", "frage", "Antwort")

        val result = mergeDeck(deck(existingId, 1, archived), deck(importedId, 1, withId), ImportStrategy.UPDATE)

        assertThat(result.changes).containsExactly(Updated(archived, withId.copy(deckId = existingId)))
    }

    @Test
    fun updateLeavesAlreadyArchivedMissingCardsUnchanged() {
        val archived = drop.copy(archived = true)
        val result = mergeDeck(deck(existingId, 1, archived), deck(importedId, 1), ImportStrategy.UPDATE)
        assertThat(result.changes).containsExactly(Unchanged(archived))
    }

    @Test
    fun explicitIdMatchTakesPrecedenceOverEarlierQuestionMatch() {
        val target = card(existingId, "1", "Frage?", "a")
        val byQuestion = card(importedId, null, "Frage?", "b")
        val byId = card(importedId, "1", "Frage?", "c")

        val result = mergeDeck(deck(existingId, 1, target), deck(importedId, 1, byQuestion, byId), ImportStrategy.UPDATE)

        assertThat(result.changes)
            .containsExactly(Added(byQuestion.copy(deckId = existingId)), Updated(target, byId.copy(deckId = existingId)))
            .inOrder()
    }

    private fun card(
        deck: DeckId,
        id: String?,
        question: String,
        answer: String,
    ) = Card(id?.let(::CardId), deck, QuestionAnswer(question, answer))

    private fun deck(
        id: DeckId,
        version: Int,
        vararg cards: Card,
    ) = Deck(id, "San A v$version", "", version, Deck.Origin.BUNDLED, cards.toList())
}
