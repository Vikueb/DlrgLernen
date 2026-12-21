package de.vikueb.dlrglernen.domain.model

/** A stored deck, the aggregate owning its cards. */
data class Deck(
    val id: DeckId,
    val title: String,
    val description: String,
    val version: Int,
    val origin: Origin,
    val cards: List<Card>,
    val category: DeckCategory = DeckCategory.SONSTIGES,
) {
    init {
        requireValidDeck(title, description, version, cards)
    }

    val activeCards: List<Card> get() = cards.filterNot { it.archived }

    enum class Origin { BUNDLED, USER }
}

/** A deck read from a file or generated, before it is merged into a stored [Deck]; it has no origin yet. */
data class ImportedDeck(
    val id: DeckId,
    val title: String,
    val description: String,
    val version: Int,
    val cards: List<Card>,
    val category: DeckCategory = DeckCategory.SONSTIGES,
) {
    init {
        requireValidDeck(title, description, version, cards)
    }
}

private fun requireValidDeck(
    title: String,
    description: String,
    version: Int,
    cards: List<Card>,
) {
    TextField.TITLE.requireValid(title)
    TextField.DESCRIPTION.requireValid(description)
    require(version >= 1) { "deck version must be at least 1" }
    require(cards.distinctBy { it.id }.size == cards.size) { "card ids must be unique within a deck" }
}
