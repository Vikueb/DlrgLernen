package de.vikueb.dlrglernen.domain.model

import java.text.Normalizer
import java.util.Locale

/** Content key of a card: its normalized question. Used to match cards across imports and to derive ids. */
@JvmInline
internal value class CardKey private constructor(
    val normalizedQuestion: String,
) {
    companion object {
        private val formatChars = Regex("\\p{Cf}+")
        private val punctuation = Regex("\\p{P}+")
        private val whitespace = Regex("\\s+")

        fun of(card: Card) = CardKey(normalize(card.question))

        /** NFKC, format characters removed, punctuation as word separator, whitespace collapsed, lowercased. */
        fun normalize(text: String): String =
            Normalizer
                .normalize(text, Normalizer.Form.NFKC)
                .replace(formatChars, "")
                .replace(punctuation, " ")
                .replace(whitespace, " ")
                .trim()
                .lowercase(Locale.ROOT)
    }
}
