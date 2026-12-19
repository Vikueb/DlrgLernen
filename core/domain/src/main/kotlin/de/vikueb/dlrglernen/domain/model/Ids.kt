package de.vikueb.dlrglernen.domain.model

/** Stable identifier of a card, as given by the deck source; survives content edits and re-imports. */
@JvmInline
value class CardId(
    val value: String,
) {
    init {
        requireNotBlank(value, "card id")
    }
}

/** Identifier of a deck. */
@JvmInline
value class DeckId(
    val value: String,
) {
    init {
        requireNotBlank(value, "deck id")
    }
}
