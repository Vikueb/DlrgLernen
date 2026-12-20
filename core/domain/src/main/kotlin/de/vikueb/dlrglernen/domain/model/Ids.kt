package de.vikueb.dlrglernen.domain.model

import java.security.MessageDigest

/** Stable identifier of a card; survives content edits and re-imports. */
@JvmInline
value class CardId(
    val value: String,
) {
    init {
        require(PATTERN.matches(value)) { "card id must match ${PATTERN.pattern}" }
    }

    companion object {
        val PATTERN = Regex("[A-Za-z0-9._-]{1,100}")
        private const val HASH_BYTES = 6

        /** The id for an untrusted [value] (e.g. a navigation route), or null if it is not a valid id. */
        fun parseOrNull(value: String): CardId? = if (PATTERN.matches(value)) CardId(value) else null

        /** Deterministic id for a card that has none: deck id plus a short hash of the normalized question. */
        fun derive(
            deckId: DeckId,
            question: String,
        ): CardId {
            val digest = MessageDigest.getInstance("SHA-256").digest(CardKey.normalize(question).toByteArray())
            return CardId("${deckId.value}.q-${digest.toHexString(0, HASH_BYTES)}")
        }
    }
}

/** Identifier of a deck; shorter than a [CardId] so derived card ids stay within the card id pattern. */
@JvmInline
value class DeckId(
    val value: String,
) {
    init {
        require(PATTERN.matches(value)) { "deck id must match ${PATTERN.pattern}" }
    }

    companion object {
        val PATTERN = Regex("[A-Za-z0-9._-]{1,64}")

        /** The id for an untrusted [value] (e.g. a navigation route), or null if it is not a valid id. */
        fun parseOrNull(value: String): DeckId? = if (PATTERN.matches(value)) DeckId(value) else null
    }
}
