package de.vikueb.dlrglernen.domain.model

/** Content key of a card: its normalized question. Used to match cards across imports and to derive ids. */
@JvmInline
internal value class CardKey private constructor(
    val normalizedQuestion: String,
) {
    companion object {
        fun of(card: Card) = CardKey(normalize(card.question))

        /** See [normalizeForSearch]. */
        fun normalize(text: String): String = normalizeForSearch(text)
    }
}
