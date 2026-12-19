package de.vikueb.dlrglernen.domain.format

import de.vikueb.dlrglernen.domain.model.Deck

sealed interface DeckParseResult {
    data class Success(
        val deck: Deck,
    ) : DeckParseResult

    data class Failure(
        val errors: List<ValidationError>,
    ) : DeckParseResult
}

/** A problem in a deck file; [path] is a JSONPath-like location such as `$.cards[3].question`. */
data class ValidationError(
    val path: String,
    val message: String,
)

/** Limits protecting against oversized or abusive (user-uploaded, untrusted) deck files. */
data class DeckFormatLimits(
    val maxInputLength: Int = 8_000_000,
    val maxCards: Int = 5_000,
    val maxShortTextLength: Int = 300,
    val maxQuestionLength: Int = 1_000,
    val maxTextLength: Int = 4_000,
    val maxOptions: Int = 10,
    val maxTags: Int = 20,
    val maxFlags: Int = 10,
    val maxErrors: Int = 100,
)
