package de.vikueb.dlrglernen.domain.format

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.SourceLink
import de.vikueb.dlrglernen.domain.model.ValidationCode
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

sealed interface DeckParseResult {
    data class Success(
        val deck: ImportedDeck,
    ) : DeckParseResult

    data class Failure(
        val errors: List<ValidationError>,
    ) : DeckParseResult
}

sealed interface DeckEncodeResult {
    data class Success(
        val json: String,
    ) : DeckEncodeResult

    data class TooManyCards(
        val count: Int,
        val maxCards: Int,
    ) : DeckEncodeResult

    data class TooLarge(
        val bytes: Int,
        val maxBytes: Int,
    ) : DeckEncodeResult
}

/**
 * A problem in a deck file. [path] is a JSONPath-like location such as `$.cards[3].question`; [code] says what is
 * wrong (for translated texts); [message] is a fixed English detail that never echoes file content (except a
 * short, escaped excerpt of unknown field names).
 */
data class ValidationError(
    val path: String,
    val code: ValidationCode,
    val message: String,
)

/**
 * File-level limits for untrusted deck files; per-field rules live in the domain (`TextField`, `CardLimits`).
 * [maxInputBytes] is also the contract for callers reading a file (e.g. via SAF): stop reading beyond it.
 */
data class DeckFormatLimits(
    val maxInputBytes: Int = 4 * 1024 * 1024,
    val maxCards: Int = 5_000,
    val maxErrors: Int = 100,
)

/** Versioned JSON deck file format: [decode] never throws on bad input; [encode] only yields re-importable files. */
class DeckFormat(
    val limits: DeckFormatLimits = DeckFormatLimits(),
) {
    fun decode(json: String): DeckParseResult {
        if (json.length > limits.maxInputBytes || json.utf8Size() > limits.maxInputBytes) {
            return DeckParseResult.Failure(
                listOf(ValidationError("$", ValidationCode.TOO_LARGE, "must be at most ${limits.maxInputBytes} bytes (UTF-8)")),
            )
        }
        preScan(json, limits.maxJsonValues)?.let { return DeckParseResult.Failure(listOf(it)) }
        val root =
            try {
                Json.parseToJsonElement(json)
            } catch (_: SerializationException) {
                return DeckParseResult.Failure(listOf(ValidationError("$", ValidationCode.NOT_JSON, "is not valid JSON")))
            }
        return DeckFileReader(limits).read(root)
    }

    fun encode(deck: Deck): DeckEncodeResult {
        val cards = deck.activeCards
        if (cards.size > limits.maxCards) return DeckEncodeResult.TooManyCards(cards.size, limits.maxCards)
        val dto =
            DeckFileDto(
                FORMAT_VERSION,
                DeckMetaDto(
                    deck.id.value,
                    deck.title,
                    deck.description,
                    deck.version,
                    WireNames.wireName(deck.category),
                    deck.passPercent,
                ),
                cards.map {
                    it.toDto()
                },
            )
        val json = prettyJson.encodeToString(DeckFileDto.serializer(), dto)
        val bytes = json.utf8Size()
        return if (bytes > limits.maxInputBytes) DeckEncodeResult.TooLarge(bytes, limits.maxInputBytes) else DeckEncodeResult.Success(json)
    }

    companion object {
        /** Current version; [decode] accepts 1..[FORMAT_VERSION] (see docs/deck-format.md, "Evolution"). */
        const val FORMAT_VERSION = 1

        private val prettyJson =
            Json {
                prettyPrint = true
                explicitNulls = false
            }
    }
}

private fun Card.toDto(): CardDto {
    val qa = content as? QuestionAnswer
    val mc = content as? MultipleChoice
    return CardDto(
        id = id.value,
        type = if (mc != null) WireNames.TYPE_MC else WireNames.TYPE_QA,
        question = question,
        answer = qa?.answer,
        options = mc?.options,
        correct = mc?.correctIndices?.sorted(),
        explanation = mc?.explanation,
        provenance = WireNames.wireName(provenance),
        source = sourceReference,
        tags = tags,
        flags =
            contentFlags.map {
                ContentFlagDto(
                    WireNames.wireName(it.severity),
                    it.note,
                    WireNames.wireName(it.provenance),
                    it.reference,
                    it.links.map(SourceLink::url),
                )
            },
    )
}

/** UTF-8 size without allocating; lone surrogates are over-counted, which is fine for a limit. */
internal fun String.utf8Size(): Int = sumOf(::utf8Bytes)

private fun utf8Bytes(char: Char): Int =
    when {
        char.code < 0x80 -> 1
        char.code < 0x800 || char.isSurrogate() -> 2
        else -> 3
    }
