package de.vikueb.dlrglernen.data.repository

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.NOW
import de.vikueb.dlrglernen.data.access
import de.vikueb.dlrglernen.data.deck
import de.vikueb.dlrglernen.data.firstReview
import de.vikueb.dlrglernen.data.inMemoryDatabase
import de.vikueb.dlrglernen.data.qa
import de.vikueb.dlrglernen.data.rowCount
import de.vikueb.dlrglernen.domain.bundled.SyncBundledDecks
import de.vikueb.dlrglernen.domain.merge.CardChange
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.MergeResult
import de.vikueb.dlrglernen.domain.merge.mergeDeck
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class RoomDeckRepositoryTest {
    private val db = inMemoryDatabase()
    private val decks = RoomDeckRepository(db.access())
    private val reviews = RoomReviewRepository(db.access())
    private val chats = RoomChatRepository(db.access(), Clock.fixed(NOW, ZoneOffset.UTC))
    private val sanA = DeckId("san-a")

    @After
    fun closeDb() = db.close()

    @Test
    fun storesAndLoadsADeckWithAllCardFieldsInOrder() =
        runTest {
            val mc =
                Card(
                    id = CardId("mc"),
                    content = MultipleChoice("Notruf?", listOf("110", "112"), setOf(1), "EU-weit"),
                    provenance = Provenance.AI,
                    sourceReference = "Kap. 1",
                    tags = listOf("Notruf"),
                    contentFlags = listOf(ContentFlag(ContentFlag.Severity.INFO, "Hinweis", Provenance.AI, "ERC")),
                    archived = true,
                )
            val stored =
                deck(qa("2"), mc, qa("1"), origin = Deck.Origin.USER, version = 3)
                    .copy(description = "Beschreibung", category = DeckCategory.SANITAETSWESEN, passPercent = 70)

            decks.create(stored)

            assertThat(decks.deck(sanA)).isEqualTo(stored)
        }

    @Test
    fun aDeckNoLongerShippedIsHandedOverWithItsProgress() =
        runTest {
            val stored = deck(qa("1"), qa("2"))
            decks.create(stored)
            reviews.saveReview(sanA, CardId("1"), firstReview())

            SyncBundledDecks({ emptyList() }, decks, failOnInvalidFile = true)()

            assertThat(decks.deck(sanA)).isEqualTo(stored.copy(origin = Deck.Origin.USER))
            assertThat(reviews.studyItems(sanA).single { it.card.id.value == "1" }.review).isNotNull()
        }

    @Test
    fun returnsNullForAnUnknownDeck() =
        runTest {
            assertThat(decks.deck(DeckId("unknown"))).isNull()
        }

    @Test
    fun refusesToCreateADeckTwice() =
        runTest {
            decks.create(deck(qa("1")))

            assertThat(runCatching { decks.create(deck(qa("2"))) }.isFailure).isTrue()
            assertThat(decks.deck(sanA)?.cards).containsExactly(qa("1"))
        }

    @Test
    fun summarizesDecksWithTheirActiveCardCountOrderedByGermanTitle() =
        runTest {
            decks.create(deck(qa("1"), qa("2"), qa("archived").copy(archived = true), title = "Zelt"))
            decks.create(deck(id = "u", title = "Übung", origin = Deck.Origin.USER).copy(category = DeckCategory.EINSATZ, passPercent = 75))
            decks.create(deck(id = "a", title = "anfang"))

            assertThat(decks.observeSummaries().first())
                .containsExactly(
                    DeckSummary(DeckId("a"), "anfang", "", Deck.Origin.BUNDLED, 1, cardCount = 0),
                    DeckSummary(DeckId("u"), "Übung", "", Deck.Origin.USER, 1, cardCount = 0, DeckCategory.EINSATZ, passPercent = 75),
                    DeckSummary(sanA, "Zelt", "", Deck.Origin.BUNDLED, 1, cardCount = 2),
                ).inOrder()
        }

    @Test
    fun updateMergeKeepsProgressAndChatOfMatchedCardsAndArchivesMissingOnes() =
        runTest {
            val existing = deck(qa("1", answer = "alt"), qa("old-2", question = "Eigene Frage?"), qa("3"))
            decks.create(existing)
            reviews.saveReview(sanA, CardId("old-2"), firstReview())
            reviews.saveReview(sanA, CardId("3"), firstReview())
            chats.appendExchange(sanA, CardId("old-2"), "Warum?", "Darum.", ChatMessage.Status.COMPLETE)
            val imported = ImportedDeck(sanA, "San A neu", "neu", 2, listOf(qa("new"), qa("new-2", question = "eigene frage"), qa("1")))
            val result = mergeDeck(existing, imported, ImportStrategy.UPDATE).let { it.copy(deck = it.deck.copy(version = 2)) }

            decks.applyMerge(result)

            assertThat(decks.deck(sanA)).isEqualTo(result.deck)
            val states = reviews.studyItems(sanA).associate { it.card.id.value to it.review }
            assertThat(states.keys).containsExactly("new", "new-2", "1").inOrder()
            assertThat(states["new-2"]).isNotNull()
            assertThat(chats.observe(sanA, CardId("new-2")).first().map { it.text }).containsExactly("Warum?", "Darum.").inOrder()
            decks.applyMerge(mergeDeck(result.deck, imported.copy(cards = imported.cards + qa("3")), ImportStrategy.UPDATE))
            assertThat(reviews.studyItems(sanA).single { it.card.id.value == "3" }.review).isNotNull()
        }

    @Test
    fun replaceMergeDeletesOldCardsWithTheirProgress() =
        runTest {
            val existing = deck(qa("1"), qa("2"))
            decks.create(existing)
            reviews.saveReview(sanA, CardId("1"), firstReview())
            chats.appendExchange(sanA, CardId("1"), "Frage", "Antwort", ChatMessage.Status.COMPLETE)
            val imported = ImportedDeck(sanA, "San A", "", 1, listOf(qa("1"), qa("3")))

            decks.applyMerge(mergeDeck(existing, imported, ImportStrategy.REPLACE))

            assertThat(decks.deck(sanA)?.cards).containsExactly(qa("1"), qa("3")).inOrder()
            assertThat(reviews.studyItems(sanA).map { it.review }).containsExactly(null, null)
            assertNoProgressOrChatsLeft()
            assertThat(reviews.reviewLogs(NOW.minusSeconds(1))).hasSize(1)
        }

    @Test
    fun refusesToApplyAMergeOfAMissingDeck() =
        runTest {
            val other = deck(qa("1"), id = "other")
            val result = mergeDeck(other, ImportedDeck(other.id, "x", "", 1, emptyList()), ImportStrategy.EXTEND)

            assertThat(runCatching { decks.applyMerge(result) }.exceptionOrNull()).isInstanceOf(IllegalStateException::class.java)
        }

    @Test
    fun updatesTheStoredDeckInOneStep() =
        runTest {
            decks.create(deck(qa("1", answer = "alt")))
            val imported = ImportedDeck(sanA, "San A", "", 2, listOf(qa("1"), qa("2")))

            val result = decks.update(sanA) { stored -> mergeDeck(stored, imported, ImportStrategy.UPDATE, version = 2) }

            assertThat(decks.deck(sanA)).isEqualTo(result?.deck)
            assertThat(result?.deck?.cards).containsExactly(qa("1"), qa("2")).inOrder()
            assertThat(decks.update(sanA) { null }).isNull()
            assertThat(decks.update(DeckId("missing")) { error("not called") }).isNull()
        }

    @Test
    fun writesOnlyCardRowsThatChanged() =
        runTest {
            val stored = deck(qa("1"), qa("2"), qa("3"))
            decks.create(stored)
            countCardUpdates()
            val imported = ImportedDeck(sanA, "San A", "", 1, listOf(qa("1"), qa("2", answer = "neu"), qa("3")))

            decks.applyMerge(mergeDeck(stored, imported, ImportStrategy.UPDATE))

            assertThat(db.rowCount("card_updates")).isEqualTo(1)
        }

    @Test
    fun deletesAUserDeckWithItsCardsProgressAndChats() =
        runTest {
            decks.create(deck(qa("1"), origin = Deck.Origin.USER))
            reviews.saveReview(sanA, CardId("1"), firstReview())
            chats.appendExchange(sanA, CardId("1"), "Frage", "Antwort", ChatMessage.Status.COMPLETE)

            decks.delete(sanA)

            assertThat(decks.deck(sanA)).isNull()
            assertThat(db.rowCount("cards")).isEqualTo(0)
            assertNoProgressOrChatsLeft()
            assertThat(reviews.reviewLogs(NOW.minusSeconds(1))).hasSize(1)
        }

    @Test
    fun renamesAndRecategorizesAUserDeckKeepingCardsAndProgress() =
        runTest {
            decks.create(deck(qa("1"), origin = Deck.Origin.USER))
            reviews.saveReview(sanA, CardId("1"), firstReview())

            decks.rename(sanA, "Neu")
            decks.changeCategory(sanA, DeckCategory.EINSATZ)

            val stored = decks.deck(sanA)
            assertThat(stored?.title).isEqualTo("Neu")
            assertThat(stored?.category).isEqualTo(DeckCategory.EINSATZ)
            assertThat(stored?.cards).containsExactly(qa("1"))
            assertThat(reviews.studyItems(sanA).single().review).isNotNull()
        }

    @Test
    fun aMergeStoresThePassPercentOfTheResult() =
        runTest {
            val existing = deck(qa("1"), origin = Deck.Origin.USER).copy(passPercent = 70)
            decks.create(existing)

            decks.applyMerge(MergeResult(existing.copy(passPercent = null), existing.cards.map(CardChange::Unchanged)))

            assertThat(decks.deck(sanA)?.passPercent).isNull()
        }

    @Test
    fun renamingKeepsACategoryChangedMeanwhile() =
        runTest {
            decks.create(deck(qa("1"), origin = Deck.Origin.USER))
            decks.changeCategory(sanA, DeckCategory.EINSATZ)
            decks.rename(sanA, "Neu")
            assertThat(decks.deck(sanA)?.category).isEqualTo(DeckCategory.EINSATZ)
        }

    @Test
    fun bundledAndMissingDecksAreNeitherRenamedNorRecategorized() =
        runTest {
            val bundled = deck(qa("1"))
            decks.create(bundled)

            for (id in listOf(sanA, DeckId("missing"))) {
                assertThat(runCatching { decks.rename(id, "Neu") }.exceptionOrNull()).isInstanceOf(IllegalStateException::class.java)
                assertThat(
                    runCatching { decks.changeCategory(id, DeckCategory.EINSATZ) }.exceptionOrNull(),
                ).isInstanceOf(IllegalStateException::class.java)
            }
            assertThat(decks.deck(sanA)).isEqualTo(bundled)
            assertThat(runCatching { decks.delete(DeckId("missing")) }.exceptionOrNull()).isInstanceOf(IllegalStateException::class.java)
        }

    @Test
    fun deletesABundledDeckWithItsCardsProgressAndChats() =
        runTest {
            decks.create(deck(qa("1")))
            reviews.saveReview(sanA, CardId("1"), firstReview())
            chats.appendExchange(sanA, CardId("1"), "Frage", "Antwort", ChatMessage.Status.COMPLETE)

            decks.delete(sanA)

            assertThat(decks.deck(sanA)).isNull()
            assertThat(db.rowCount("cards")).isEqualTo(0)
            assertNoProgressOrChatsLeft()
        }

    @Test
    fun renamingRejectsAnInvalidTitle() =
        runTest {
            decks.create(deck(qa("1"), origin = Deck.Origin.USER))
            assertThat(runCatching { decks.rename(sanA, " ") }.exceptionOrNull()).isInstanceOf(IllegalArgumentException::class.java)
            assertThat(decks.deck(sanA)?.title).isEqualTo("San A")
        }

    private fun countCardUpdates() =
        db.openHelper.writableDatabase.run {
            execSQL("CREATE TABLE card_updates (rowId INTEGER)")
            execSQL("CREATE TRIGGER count_card_updates AFTER UPDATE ON cards BEGIN INSERT INTO card_updates VALUES (NEW.rowId); END")
        }

    private fun assertNoProgressOrChatsLeft() =
        listOf("review_states", "chat_messages").forEach { assertThat(db.rowCount(it)).isEqualTo(0) }
}
