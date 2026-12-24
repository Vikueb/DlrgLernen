package de.vikueb.dlrglernen.domain.bundled

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DeckCatalogTest {
    private val sanA = DeckId("san-a")
    private val rs = DeckId("rs-silber")

    private val files =
        listOf(
            file("rs-silber", "Rettungsschwimmen Silber", "rettungsschwimmen", qa = 2, mc = 1),
            BundledDeckFile("broken.json", "not json"),
            file("san-a", "Sanitätsausbildung A", "sanitaetswesen", qa = 3, mc = 2, passPercent = 80),
        )
    private val catalog = BundledDeckCatalog({ files })

    @Test
    fun listsEveryValidBundledDeckWithItsCardCountsByTitle() =
        runTest {
            assertThat(catalog.entries())
                .containsExactly(
                    CatalogDeck(rs, "Rettungsschwimmen Silber", "Beschreibung rs-silber", DeckCategory.RETTUNGSSCHWIMMEN, 3, 1),
                    CatalogDeck(sanA, "Sanitätsausbildung A", "Beschreibung san-a", DeckCategory.SANITAETSWESEN, 5, 2),
                ).inOrder()
        }

    @Test
    fun givesTheWholeDeckById() =
        runTest {
            assertThat(catalog.deck(sanA)?.cards).hasSize(5)
            assertThat(catalog.deck(sanA)?.passPercent).isEqualTo(80)
            assertThat(catalog.deck(DeckId("missing"))).isNull()
        }

    @Test
    fun addingCreatesTheDeckAsBundledOnce() =
        runTest {
            val decks = FakeDeckRepository()
            val add = AddCatalogDeck(catalog, decks)

            assertThat(add(sanA)).isEqualTo(AddCatalogDeck.Result.ADDED)
            val stored = checkNotNull(decks.deck(sanA))
            assertThat(stored.origin).isEqualTo(Deck.Origin.BUNDLED)
            assertThat(stored.title).isEqualTo("Sanitätsausbildung A")
            assertThat(stored.version).isEqualTo(4)
            assertThat(stored.category).isEqualTo(DeckCategory.SANITAETSWESEN)
            assertThat(stored.passPercent).isEqualTo(80)
            assertThat(stored.cards).hasSize(5)

            assertThat(add(sanA)).isEqualTo(AddCatalogDeck.Result.ALREADY_ADDED)
            assertThat(decks.writes).isEqualTo(1)
        }

    @Test
    fun aUserDeckWithTheSameIdIsNeverReplaced() =
        runTest {
            val own = Deck(sanA, "Meins", "", 1, Deck.Origin.USER, emptyList())
            val decks = FakeDeckRepository(own)
            assertThat(AddCatalogDeck(catalog, decks)(sanA)).isEqualTo(AddCatalogDeck.Result.BLOCKED_BY_USER_DECK)
            assertThat(decks.deck(sanA)).isEqualTo(own)
        }

    @Test
    fun anUnknownIdIsNotFound() =
        runTest {
            val decks = FakeDeckRepository()
            assertThat(AddCatalogDeck(catalog, decks)(DeckId("missing"))).isEqualTo(AddCatalogDeck.Result.NOT_FOUND)
            assertThat(decks.writes).isEqualTo(0)
        }

    private fun file(
        id: String,
        title: String,
        category: String,
        qa: Int,
        mc: Int,
        passPercent: Int? = null,
    ): BundledDeckFile {
        val qaCards =
            (1..qa).map {
                """{"id": "$id.q$it", "type": "qa", "question": "Frage $it?", "answer": "Antwort", "provenance": "author"}"""
            }
        val mcCards =
            (1..mc).map {
                """{"id": "$id.m$it", "type": "mc", "question": "Welche $it?", "options": ["A", "B"], "correct": [0], "provenance": "author"}"""
            }
        val pass = passPercent?.let { ", \"passPercent\": $it" }.orEmpty()
        return BundledDeckFile(
            "$id.json",
            """{"formatVersion": 1, "deck": {"id": "$id", "title": "$title", "description": "Beschreibung $id", "version": 4, "category": "$category"$pass},
               "cards": [${(qaCards + mcCards).joinToString()}]}""",
        )
    }
}
