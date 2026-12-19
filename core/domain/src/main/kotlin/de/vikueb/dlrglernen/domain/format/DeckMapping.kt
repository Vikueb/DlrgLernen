package de.vikueb.dlrglernen.domain.format

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer

private const val TYPE_QA = "qa"
private const val TYPE_MC = "mc"

/** Maps DTOs to the domain; throws [IllegalArgumentException] when a domain invariant is violated. */
internal fun CardDto.toDomain(deckId: DeckId) =
    Card(
        id = id?.let(::CardId),
        deckId = deckId,
        content =
            when (type) {
                TYPE_QA -> {
                    QuestionAnswer(question, requireNotNull(answer) { "answer is required for $TYPE_QA cards" })
                }

                TYPE_MC -> {
                    MultipleChoice(
                        question = question,
                        options = requireNotNull(options) { "options are required for $TYPE_MC cards" },
                        correctIndices = requireNotNull(correct) { "correct is required for $TYPE_MC cards" }.toSet(),
                        explanation = explanation,
                    )
                }

                else -> {
                    throw IllegalArgumentException("type must be '$TYPE_QA' or '$TYPE_MC'")
                }
            },
        sourceReference = source,
        tags = tags,
        contentFlags = flags.map { it.toDomain() },
    )

private fun ContentFlagDto.toDomain() =
    ContentFlag(
        severity = requireNotNull(ContentFlag.Severity.entries.find { it.wireName == severity }) { "unknown flag severity" },
        note = note,
        reference = reference,
    )

internal fun Deck.toDto() =
    DeckFileDto(
        formatVersion = DeckFormat.FORMAT_VERSION,
        deck = DeckMetaDto(id.value, title, description, version),
        cards = activeCards.map { it.toDto() },
    )

private fun Card.toDto(): CardDto {
    val base =
        CardDto(
            id = id?.value,
            type = TYPE_QA,
            question = question,
            source = sourceReference,
            tags = tags,
            flags = contentFlags.map { ContentFlagDto(it.severity.wireName, it.note, it.reference) },
        )
    return when (val c = content) {
        is QuestionAnswer -> {
            base.copy(answer = c.answer)
        }

        is MultipleChoice -> {
            base.copy(
                type = TYPE_MC,
                options = c.options,
                correct = c.correctIndices.sorted(),
                explanation = c.explanation,
            )
        }
    }
}

private val ContentFlag.Severity.wireName get() = name.lowercase()
