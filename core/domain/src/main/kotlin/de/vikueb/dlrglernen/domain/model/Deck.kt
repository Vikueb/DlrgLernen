package de.vikueb.dlrglernen.domain.model

data class Deck(
    val id: DeckId,
    val title: String,
    val description: String,
    val version: Int,
    val origin: Origin,
    val cards: List<Card>,
) {
    init {
        requireNotBlank(title, "deck title")
        require(version >= 1) { "deck version must be at least 1" }
        require(cards.all { it.deckId == id }) { "all cards must belong to deck ${id.value}" }
        val ids = cards.mapNotNull { it.id }
        require(ids.size == ids.toSet().size) { "card ids must be unique within a deck" }
    }

    val activeCards: List<Card> get() = cards.filterNot { it.archived }

    enum class Origin { BUNDLED, USER }
}
