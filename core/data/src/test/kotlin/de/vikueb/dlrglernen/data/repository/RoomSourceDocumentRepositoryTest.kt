package de.vikueb.dlrglernen.data.repository

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.NOW
import de.vikueb.dlrglernen.data.access
import de.vikueb.dlrglernen.data.deck
import de.vikueb.dlrglernen.data.inMemoryDatabase
import de.vikueb.dlrglernen.data.qa
import de.vikueb.dlrglernen.data.rowCount
import de.vikueb.dlrglernen.domain.document.DocumentLimits
import de.vikueb.dlrglernen.domain.document.DocumentRejection
import de.vikueb.dlrglernen.domain.document.NewSourceDocument
import de.vikueb.dlrglernen.domain.document.PassageDraft
import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.document.SourceKind
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.mergeDeck
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class RoomSourceDocumentRepositoryTest {
    private val db = inMemoryDatabase()
    private val decks = RoomDeckRepository(db.access())
    private val documents = RoomSourceDocumentRepository(db.access(), Clock.fixed(NOW, ZoneOffset.UTC))
    private val sanA = DeckId("san-a")

    @After
    fun closeDb() = db.close()

    @Test
    fun storesADocumentWithItsPassagesInOrder() =
        runTest {
            decks.create(deck(qa("1")))

            documents.observeDocuments(sanA).test {
                assertThat(awaitItem()).isEmpty()
                assertThat(documents.add(sanA, handbook())).isNull()
                val stored = awaitItem().single()
                assertThat(stored).isEqualTo(SourceDocumentInfo(stored.id, "Teilnehmerunterlage", SourceKind.PDF, 2, 48, NOW))
            }
            val passages = documents.passages(sanA)
            assertThat(passages.map { it.text }).containsExactly("Seitenlage bei Bewusstlosigkeit", "Guedeltubus", "Schock").inOrder()
            assertThat(passages.map { it.citation }).containsExactly("S. 5", "S. 5", "PDF-S. 2").inOrder()
            assertThat(passages.map { it.documentName }.distinct()).containsExactly("Teilnehmerunterlage")
        }

    @Test
    fun aDocumentBeyondTheLimitsIsNotStored() =
        runTest {
            decks.create(deck(qa("1")))
            documents.add(sanA, handbook())

            val rejection = documents.add(sanA, handbook("Andere Unterlage"), DocumentLimits(maxDocuments = 1))

            assertThat(rejection).isEqualTo(DocumentRejection.TOO_MANY_DOCUMENTS)
            assertThat(documents.observeDocuments(sanA).first()).hasSize(1)
            assertThat(db.rowCount("source_passages")).isEqualTo(3)
        }

    @Test
    fun documentsOfADeckAreSearchedOnlyThere() =
        runTest {
            decks.create(deck(qa("1")))
            decks.create(deck(qa("1"), id = "rs", title = "RS"))
            documents.add(sanA, handbook())

            assertThat(documents.passages(DeckId("rs"))).isEmpty()
            assertThat(documents.observeDocuments(DeckId("rs")).first()).isEmpty()
        }

    @Test
    fun removingADocumentDeletesItsPassages() =
        runTest {
            decks.create(deck(qa("1")))
            documents.add(sanA, handbook())
            documents.add(sanA, NewSourceDocument("Notizen", SourceKind.TEXT, null, listOf(PassageDraft(0, null, null, "Eigene Notiz"))))
            val handbookId =
                documents
                    .observeDocuments(sanA)
                    .first()
                    .first()
                    .id

            documents.remove(DeckId("rs"), handbookId)
            assertThat(documents.observeDocuments(sanA).first()).hasSize(2)
            documents.remove(sanA, handbookId)

            assertThat(documents.observeDocuments(sanA).first().map { it.name }).containsExactly("Notizen")
            assertThat(documents.passages(sanA).map { it.text }).containsExactly("Eigene Notiz")
            assertThat(db.rowCount("source_passages")).isEqualTo(1)
        }

    @Test
    fun deletingTheDeckDeletesItsDocuments() =
        runTest {
            decks.create(deck(qa("1"), id = "own", origin = Deck.Origin.USER))
            documents.add(DeckId("own"), handbook())

            decks.delete(DeckId("own"))

            assertThat(db.rowCount("source_documents")).isEqualTo(0)
            assertThat(db.rowCount("source_passages")).isEqualTo(0)
        }

    @Test
    fun anUpdateOfTheBundledDeckKeepsItsDocuments() =
        runTest {
            decks.create(deck(qa("1")))
            documents.add(sanA, handbook())
            val imported = ImportedDeck(sanA, "San A", "", 2, listOf(qa("1", answer = "neu"), qa("2")))

            decks.update(sanA) { stored -> mergeDeck(stored, imported, ImportStrategy.UPDATE, version = 2) }

            assertThat(documents.passages(sanA)).hasSize(3)
        }

    @Test
    fun theSameDocumentAddedAgainReplacesTheOldOne() =
        runTest {
            decks.create(deck(qa("1")))
            documents.add(sanA, handbook())

            // Even at the document limit: the copy takes the place of the original instead of being rejected.
            assertThat(documents.add(sanA, handbook(), DocumentLimits(maxDocuments = 1))).isNull()

            assertThat(documents.observeDocuments(sanA).first()).hasSize(1)
            assertThat(db.rowCount("source_passages")).isEqualTo(3)
            assertThat(documents.add(sanA, handbook("Teilnehmerunterlage (2)"))).isNull()
            assertThat(documents.observeDocuments(sanA).first()).hasSize(2)
        }

    @Test
    fun aDocumentNeedsItsDeck() =
        runTest {
            assertThrows(IllegalStateException::class.java) { kotlinx.coroutines.runBlocking { documents.add(sanA, handbook()) } }
        }

    private fun handbook(name: String = "Teilnehmerunterlage") =
        NewSourceDocument(
            name,
            SourceKind.PDF,
            2,
            listOf(
                PassageDraft(0, 0, "5", "Seitenlage bei Bewusstlosigkeit"),
                PassageDraft(1, 0, "5", "Guedeltubus"),
                PassageDraft(2, 1, null, "Schock"),
            ),
        )
}
