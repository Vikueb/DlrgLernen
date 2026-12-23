package de.vikueb.dlrglernen.domain.model

/** Allowed values of a deck's optional exam pass mark, in percent of correctly answered questions. */
val PASS_PERCENT_RANGE = 1..100

/**
 * A stored deck, the aggregate owning its cards. [passPercent] is the optional pass mark of the exam simulation
 * (null: the result shows only the score).
 */
data class Deck(
    val id: DeckId,
    val title: String,
    val description: String,
    val version: Int,
    val origin: Origin,
    val cards: List<Card>,
    val category: DeckCategory = DeckCategory.SONSTIGES,
    val passPercent: Int? = null,
) {
    init {
        requireValidDeck(title, description, version, cards, passPercent)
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
    val passPercent: Int? = null,
) {
    init {
        requireValidDeck(title, description, version, cards, passPercent)
    }
}

private fun requireValidDeck(
    title: String,
    description: String,
    version: Int,
    cards: List<Card>,
    passPercent: Int?,
) {
    TextField.TITLE.requireValid(title)
    TextField.DESCRIPTION.requireValid(description)
    require(version >= 1) { "deck version must be at least 1" }
    require(passPercent == null || passPercent in PASS_PERCENT_RANGE) { "pass percent must be in $PASS_PERCENT_RANGE" }
    require(cards.distinctBy { it.id }.size == cards.size) { "card ids must be unique within a deck" }
}
