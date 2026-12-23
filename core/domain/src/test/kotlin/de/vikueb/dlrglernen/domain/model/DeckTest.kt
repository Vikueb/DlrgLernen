package de.vikueb.dlrglernen.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class DeckTest {
    private val deckId = DeckId("san-a")

    @Test
    fun deckRequiresValidTitleAndPositiveVersion() {
        assertThrows(IllegalArgumentException::class.java) { deck(title = " ") }
        assertThrows(IllegalArgumentException::class.java) { deck(version = 0) }
        assertThrows(IllegalArgumentException::class.java) { ImportedDeck(deckId, "", "", 1, emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { ImportedDeck(deckId, "t", "‮", 1, emptyList()) }
    }

    @Test
    fun deckRequiresUniqueCardIds() {
        assertThrows(IllegalArgumentException::class.java) { deck(cards = listOf(card("1"), card("1"))) }
        assertThrows(IllegalArgumentException::class.java) { ImportedDeck(deckId, "t", "", 1, listOf(card("1"), card("1"))) }
    }

    @Test
    fun aPassPercentMustBeBetweenOneAndHundred() {
        listOf(0, 101).forEach { percent ->
            assertThrows(IllegalArgumentException::class.java) { deck().copy(passPercent = percent) }
            assertThrows(IllegalArgumentException::class.java) { ImportedDeck(deckId, "t", "", 1, emptyList(), passPercent = percent) }
        }
        assertThat(deck().copy(passPercent = 1).passPercent).isEqualTo(1)
        assertThat(deck().copy(passPercent = 100).passPercent).isEqualTo(100)
        assertThat(deck().passPercent).isNull()
    }

    @Test
    fun activeCardsExcludeArchivedOnes() {
        val active = card("1")
        val archived = card("2").copy(archived = true)
        assertThat(deck(cards = listOf(active, archived)).activeCards).containsExactly(active)
    }

    private fun deck(
        title: String = "San A",
        version: Int = 1,
        cards: List<Card> = emptyList(),
    ) = Deck(deckId, title, "Sanitätsausbildung A", version, Deck.Origin.BUNDLED, cards)

    private fun card(id: String) = Card(CardId(id), QuestionAnswer("Frage $id", "Antwort"), Provenance.AUTHOR)
}
