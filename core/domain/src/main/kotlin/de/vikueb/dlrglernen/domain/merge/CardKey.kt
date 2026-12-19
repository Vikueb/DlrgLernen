package de.vikueb.dlrglernen.domain.merge

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId

/**
 * Identity of a card across imports: the explicit [id] when both cards have one, otherwise the
 * [normalizedQuestion] (trimmed, lowercased, punctuation stripped, whitespace collapsed).
 */
data class CardKey(
    val id: CardId?,
    val normalizedQuestion: String,
) {
    fun matches(other: CardKey): Boolean =
        if (id != null && other.id != null) id == other.id else normalizedQuestion == other.normalizedQuestion

    companion object {
        private val punctuation = Regex("\\p{P}+")
        private val whitespace = Regex("\\s+")

        fun of(card: Card) = CardKey(card.id, normalize(card.question))

        fun normalize(text: String): String =
            text
                .lowercase()
                .replace(punctuation, "")
                .replace(whitespace, " ")
                .trim()
    }
}
