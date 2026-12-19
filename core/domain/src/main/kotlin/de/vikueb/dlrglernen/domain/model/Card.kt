package de.vikueb.dlrglernen.domain.model

/**
 * A single flashcard. [id] is the stable key from the deck source; cards without one (e.g. ad-hoc user cards)
 * are matched by their normalized question on re-import.
 */
data class Card(
    val id: CardId?,
    val deckId: DeckId,
    val content: CardContent,
    val sourceReference: String? = null,
    val tags: List<String> = emptyList(),
    val contentFlags: List<ContentFlag> = emptyList(),
    val archived: Boolean = false,
) {
    init {
        requireNotBlankIfPresent(sourceReference, "source reference")
        tags.forEach { requireNotBlank(it, "tag") }
    }

    val question: String get() = content.question
}
