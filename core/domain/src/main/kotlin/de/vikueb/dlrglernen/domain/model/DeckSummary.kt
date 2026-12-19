package de.vikueb.dlrglernen.domain.model

/** Overview of a stored deck without its cards. Counts cover active (non-archived) cards only. */
data class DeckSummary(
    val id: DeckId,
    val title: String,
    val description: String,
    val origin: Deck.Origin,
    val version: Int,
    val cardCount: Int,
    val newCount: Int,
    val dueCount: Int,
)
