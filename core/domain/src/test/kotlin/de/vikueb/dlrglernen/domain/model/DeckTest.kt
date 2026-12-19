package de.vikueb.dlrglernen.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class DeckTest {
    private val deckId = DeckId("san-a")

    @Test
    fun deckRequiresNonBlankTitleAndPositiveVersion() {
        assertThrows(IllegalArgumentException::class.java) { deck(title = " ") }
        assertThrows(IllegalArgumentException::class.java) { deck(version = 0) }
    }

    @Test
    fun deckRequiresAllCardsToBelongToIt() {
        assertThrows(IllegalArgumentException::class.java) { deck(cards = listOf(card("1", DeckId("other")))) }
    }

    @Test
    fun deckRequiresUniqueCardIds() {
        assertThrows(IllegalArgumentException::class.java) { deck(cards = listOf(card("1"), card("1"))) }
    }

    @Test
    fun cardsWithoutIdAreAllowedMultipleTimes() {
        val cards = listOf(card(null), card(null))
        assertThat(deck(cards = cards).cards).hasSize(2)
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

    private fun card(
        id: String?,
        deck: DeckId = deckId,
    ) = Card(id?.let(::CardId), deck, QuestionAnswer("Frage $id", "Antwort"))
}
