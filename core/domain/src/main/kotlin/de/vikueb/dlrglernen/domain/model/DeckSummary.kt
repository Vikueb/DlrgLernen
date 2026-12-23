package de.vikueb.dlrglernen.domain.model

/** A stored deck without its cards; [cardCount] counts active (non-archived) cards. */
data class DeckSummary(
    val id: DeckId,
    val title: String,
    val description: String,
    val origin: Deck.Origin,
    val version: Int,
    val cardCount: Int,
    val category: DeckCategory = DeckCategory.SONSTIGES,
    val passPercent: Int? = null,
)
