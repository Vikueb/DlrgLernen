package de.vikueb.dlrglernen.data.repository

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.NOW
import de.vikueb.dlrglernen.data.access
import de.vikueb.dlrglernen.data.deck
import de.vikueb.dlrglernen.data.inMemoryDatabase
import de.vikueb.dlrglernen.data.qa
import de.vikueb.dlrglernen.domain.document.NewSourceDocument
import de.vikueb.dlrglernen.domain.document.PassageDraft
import de.vikueb.dlrglernen.domain.document.PassageQuery
import de.vikueb.dlrglernen.domain.document.SourceKind
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.SourceDocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class IndexedDocumentSearchTest {
    private val db = inMemoryDatabase()
    private val decks = RoomDeckRepository(db.access())
    private val documents = RoomSourceDocumentRepository(db.access(), Clock.fixed(NOW, ZoneOffset.UTC))
    private val search = IndexedDocumentSearch(documents, Dispatchers.Default)
    private val sanA = DeckId("san-a")

    @After
    fun closeDb() = db.close()

    @Test
    fun findsThePassagesOfTheDecksDocuments() =
        runTest {
            decks.create(deck(qa("1")))
            documents.add(
                sanA,
                text("Unterlage", "Die stabile Seitenlage bei Bewusstlosigkeit.", "Der Guedeltubus hält die Atemwege frei."),
            )

            val found = search.search(sanA, PassageQuery("Wofür ist der Guedeltubus?"))

            assertThat(found.map { it.text }).containsExactly("Der Guedeltubus hält die Atemwege frei.")
        }

    @Test
    fun aDeckWithoutDocumentsFindsNothing() =
        runTest {
            decks.create(deck(qa("1")))

            assertThat(search.search(sanA, PassageQuery("Guedeltubus"))).isEmpty()
        }

    @Test
    fun aNewDocumentIsSearchedRightAway() =
        runTest {
            decks.create(deck(qa("1")))
            documents.add(sanA, text("Unterlage", "Die stabile Seitenlage bei Bewusstlosigkeit."))
            assertThat(search.search(sanA, PassageQuery("Tourniquet"))).isEmpty()

            documents.add(sanA, text("Notizen", "Das Tourniquet nur bei lebensbedrohlicher Blutung."))

            assertThat(search.search(sanA, PassageQuery("Tourniquet")).map { it.documentName }).containsExactly("Notizen")
        }

    @Test
    fun theIndexIsBuiltOnceAndAgainOnlyAfterItWasReleased() =
        runTest {
            decks.create(deck(qa("1")))
            documents.add(
                sanA,
                text("Unterlage", "Die stabile Seitenlage bei Bewusstlosigkeit.", "Der Guedeltubus hält die Atemwege frei."),
            )
            var builds = 0
            val counting =
                object : SourceDocumentRepository by documents {
                    override suspend fun passages(deckId: DeckId) = documents.passages(deckId).also { builds++ }
                }
            val search = IndexedDocumentSearch(counting, Dispatchers.Default)
            val query = PassageQuery("Wofür ist der Guedeltubus?")
            repeat(2) { search.search(sanA, query) }
            assertThat(builds).isEqualTo(1)

            search.release()

            assertThat(search.search(sanA, query)).hasSize(1)
            assertThat(builds).isEqualTo(2)
        }

    private fun text(
        name: String,
        vararg passages: String,
    ) = NewSourceDocument(name, SourceKind.TEXT, null, passages.mapIndexed { index, text -> PassageDraft(index, null, null, text) })
}
