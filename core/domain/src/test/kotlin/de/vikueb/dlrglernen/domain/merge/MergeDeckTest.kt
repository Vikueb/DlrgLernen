package de.vikueb.dlrglernen.domain.merge

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.merge.CardChange.Added
import de.vikueb.dlrglernen.domain.merge.CardChange.Archived
import de.vikueb.dlrglernen.domain.merge.CardChange.Removed
import de.vikueb.dlrglernen.domain.merge.CardChange.Unchanged
import de.vikueb.dlrglernen.domain.merge.CardChange.Updated
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.SourceLink
import org.junit.Test

class MergeDeckTest {
    private val keep = card("1", "Was ist ein AED?", "Defibrillator")
    private val change = card("2", "Wie tief drücken?", "4-5 cm")
    private val drop = card("3", "Veraltete Frage?", "alt")
    private val renamed = card("old-4", "Eigene Frage?", "eigene Antwort")
    private val existing = deck(keep, change, drop, renamed)

    private val changeImported = card("2", "Wie tief drücken?", "5-6 cm")
    private val renamedImported = card("new-4", "eigene frage", "eigene Antwort")
    private val fresh = card("5", "Neue Frage?", "neu")
    private val imported = imported(keep, changeImported, renamedImported, fresh)

    @Test
    fun resultAlwaysKeepsExistingIdOriginAndVersion() {
        ImportStrategy.entries.forEach { strategy ->
            val deck = mergeDeck(existing, imported, strategy).deck
            assertThat(deck.id).isEqualTo(existing.id)
            assertThat(deck.origin).isEqualTo(Deck.Origin.BUNDLED)
            assertThat(deck.version).isEqualTo(1)
        }
    }

    @Test
    fun replaceAndUpdateTakeTitleAndDescriptionFromImport() {
        listOf(ImportStrategy.REPLACE, ImportStrategy.UPDATE).forEach { strategy ->
            val deck = mergeDeck(existing, imported, strategy).deck
            assertThat(deck.title).isEqualTo("Neu")
            assertThat(deck.description).isEqualTo("neu beschrieben")
        }
    }

    @Test
    fun replaceAndUpdateTakeTheCategoryFromImportExtendKeepsItUnlessGiven() {
        val sorted = imported.copy(category = DeckCategory.SANITAETSWESEN)

        assertThat(mergeDeck(existing, sorted, ImportStrategy.REPLACE).deck.category).isEqualTo(DeckCategory.SANITAETSWESEN)
        assertThat(mergeDeck(existing, sorted, ImportStrategy.UPDATE).deck.category).isEqualTo(DeckCategory.SANITAETSWESEN)
        assertThat(mergeDeck(existing, sorted, ImportStrategy.EXTEND).deck.category).isEqualTo(DeckCategory.SONSTIGES)
        assertThat(mergeDeck(existing, sorted, ImportStrategy.EXTEND, category = DeckCategory.EINSATZ).deck.category)
            .isEqualTo(DeckCategory.EINSATZ)
    }

    @Test
    fun replaceAndUpdateTakeThePassPercentFromImportEvenIfMissing() {
        val withPassMark = existing.copy(passPercent = 70)
        listOf(ImportStrategy.REPLACE, ImportStrategy.UPDATE).forEach { strategy ->
            assertThat(mergeDeck(withPassMark, imported.copy(passPercent = 80), strategy).deck.passPercent).isEqualTo(80)
            assertThat(mergeDeck(withPassMark, imported, strategy).deck.passPercent).isNull()
        }
    }

    @Test
    fun extendKeepsTheStoredPassPercentAndTakesTheImportedOneOnlyIfMissing() {
        assertThat(mergeDeck(existing.copy(passPercent = 70), imported.copy(passPercent = 80), ImportStrategy.EXTEND).deck.passPercent)
            .isEqualTo(70)
        assertThat(mergeDeck(existing.copy(passPercent = 70), imported, ImportStrategy.EXTEND).deck.passPercent).isEqualTo(70)
        assertThat(mergeDeck(existing, imported.copy(passPercent = 80), ImportStrategy.EXTEND).deck.passPercent).isEqualTo(80)
    }

    @Test
    fun extendKeepsExistingTitleAndDescription() {
        val deck = mergeDeck(existing, imported, ImportStrategy.EXTEND).deck

        assertThat(deck.title).isEqualTo(existing.title)
        assertThat(deck.description).isEqualTo(existing.description)
    }

    @Test
    fun updateCarriesNewFlagLinksThrough() {
        val flag = ContentFlag(ContentFlag.Severity.WARNING, "Heute 5-6 cm", Provenance.AUTHOR, "ERC 2025")
        val stored = keep.copy(contentFlags = listOf(flag))
        val linked = keep.copy(contentFlags = listOf(flag.copy(links = listOf(SourceLink("https://doi.org/10.1/x")))))

        val result = mergeDeck(deck(stored), imported(linked), ImportStrategy.UPDATE)

        assertThat(result.changes).containsExactly(Updated(stored, linked))
        assertThat(
            result.deck.cards
                .single()
                .contentFlags
                .single()
                .links
                .single()
                .host,
        ).isEqualTo("doi.org")
    }

    @Test
    fun extendAddsOnlyUnknownCardsAndLeavesExistingUntouched() {
        val result = mergeDeck(existing, imported, ImportStrategy.EXTEND)

        assertThat(result.deck.cards).containsExactly(keep, change, drop, renamed, fresh).inOrder()
        assertThat(result.summary).isEqualTo(MergeSummary(added = 1, updated = 0, unchanged = 4, archived = 0, removed = 0))
        assertThat(result.discardsProgress).isFalse()
    }

    @Test
    fun extendRestoresArchivedCardsThatAreImportedAgain() {
        val archivedMatch = drop.copy(archived = true)
        val archivedOther = card("9", "Anderes?", "x").copy(archived = true)

        val result = mergeDeck(deck(archivedMatch, archivedOther), imported(drop), ImportStrategy.EXTEND)

        assertThat(result.changes).containsExactly(Updated(archivedMatch, drop), Unchanged(archivedOther)).inOrder()
        assertThat(result.summary).isEqualTo(MergeSummary(added = 0, updated = 1, unchanged = 0, archived = 0, removed = 0))
    }

    @Test
    fun replaceSwapsTheCardsAndStatesThatProgressIsDiscarded() {
        val archived = card("9", "Archiviert?", "x").copy(archived = true)
        val result = mergeDeck(deck(keep, archived), imported, ImportStrategy.REPLACE)

        assertThat(result.deck.cards).isEqualTo(imported.cards)
        assertThat(result.changes.filterIsInstance<Removed>().map { it.previous }).containsExactly(keep, archived)
        assertThat(result.summary).isEqualTo(MergeSummary(added = 4, updated = 0, unchanged = 0, archived = 0, removed = 2))
        assertThat(result.discardsProgress).isTrue()
    }

    @Test
    fun updateUpdatesChangedCardsAddsNewAndArchivesMissing() {
        val result = mergeDeck(existing, imported, ImportStrategy.UPDATE)

        assertThat(result.changes)
            .containsExactly(
                Unchanged(keep),
                Updated(previous = change, result = changeImported),
                Updated(previous = renamed, result = renamedImported),
                Added(fresh),
                Archived(drop),
            ).inOrder()
        assertThat(result.deck.cards.last()).isEqualTo(drop.copy(archived = true))
        assertThat(result.summary).isEqualTo(MergeSummary(added = 1, updated = 2, unchanged = 1, archived = 1, removed = 0))
        assertThat(result.discardsProgress).isFalse()
    }

    @Test
    fun updateReactivatesArchivedCardsAndDoesNotCountStillArchivedOnes() {
        val archivedMatch = drop.copy(archived = true)
        val stillArchived = card("9", "Anderes?", "x").copy(archived = true)

        val result = mergeDeck(deck(archivedMatch, stillArchived), imported(drop), ImportStrategy.UPDATE)

        assertThat(result.changes).containsExactly(Updated(archivedMatch, drop), Unchanged(stillArchived)).inOrder()
        assertThat(result.summary).isEqualTo(MergeSummary(added = 0, updated = 1, unchanged = 0, archived = 0, removed = 0))
    }

    @Test
    fun exactIdMatchesAreClaimedBeforeQuestionMatches() {
        val target = card("1", "Frage?", "a")
        val byQuestion = card("other", "Frage?", "b")
        val byId = card("1", "Ganz anders?", "c")

        val result = mergeDeck(deck(target), imported(byQuestion, byId), ImportStrategy.UPDATE)

        assertThat(result.changes).containsExactly(Added(byQuestion), Updated(target, byId)).inOrder()
    }

    @Test
    fun eachExistingCardMatchesAtMostOnce() {
        val target = card("1", "Frage?", "a")
        val first = card("a", "Frage?", "a")
        val second = card("b", "frage", "a")

        val result = mergeDeck(deck(target), imported(first, second), ImportStrategy.UPDATE)

        assertThat(result.changes).containsExactly(Updated(target, first), Added(second)).inOrder()
    }

    @Test
    fun resultTakesAGivenVersion() {
        ImportStrategy.entries.forEach { strategy ->
            assertThat(mergeDeck(existing, imported, strategy, version = 7).deck.version).isEqualTo(7)
        }
    }

    @Test
    fun updateArchivesOnlyMissingCardsAllowedByThePredicate() {
        val userCard = card("u", "Eigene?", "meins").copy(provenance = Provenance.USER)

        val result = mergeDeck(deck(keep, drop, userCard), imported(keep), ImportStrategy.UPDATE) { it.provenance == Provenance.AUTHOR }

        assertThat(result.changes).containsExactly(Unchanged(keep), Archived(drop), Unchanged(userCard)).inOrder()
    }

    @Test
    fun bundledDeckNeedsUpdateWhenMissingOrOutdated() {
        assertThat(needsBundledUpdate(storedVersion = null, assetVersion = 1)).isTrue()
        assertThat(needsBundledUpdate(storedVersion = 1, assetVersion = 2)).isTrue()
        assertThat(needsBundledUpdate(storedVersion = 2, assetVersion = 2)).isFalse()
        assertThat(needsBundledUpdate(storedVersion = 3, assetVersion = 2)).isFalse()
    }

    private fun card(
        id: String,
        question: String,
        answer: String,
    ) = Card(CardId(id), QuestionAnswer(question, answer), Provenance.AUTHOR)

    private fun deck(vararg cards: Card) = Deck(DeckId("san-a"), "Alt", "", 1, Deck.Origin.BUNDLED, cards.toList())

    private fun imported(vararg cards: Card) = ImportedDeck(DeckId("upload"), "Neu", "neu beschrieben", 7, cards.toList())
}
