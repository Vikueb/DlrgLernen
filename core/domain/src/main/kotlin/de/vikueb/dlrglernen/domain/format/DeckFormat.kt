package de.vikueb.dlrglernen.domain.format

import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * Versioned JSON deck file format. [decode] treats its input as untrusted: it never throws, enforces [limits]
 * and reports every problem it finds (up to [DeckFormatLimits.maxErrors]) with its path.
 */
class DeckFormat(
    private val limits: DeckFormatLimits = DeckFormatLimits(),
) {
    fun decode(
        json: String,
        origin: Deck.Origin,
    ): DeckParseResult {
        if (json.length > limits.maxInputLength) {
            return failure(ValidationError(ROOT, "file must be at most ${limits.maxInputLength} characters"))
        }
        val file =
            try {
                decodeFile(json)
            } catch (e: SerializationException) {
                return failure(e.toValidationError())
            } catch (e: UnsupportedFormat) {
                return failure(e.error)
            }
        val errors = LimitValidator(limits).validate(file).ifEmpty { return toDeck(file, origin) }
        return failure(errors)
    }

    fun encode(deck: Deck): String = json.encodeToString(DeckFileDto.serializer(), deck.toDto())

    private fun decodeFile(text: String): DeckFileDto {
        val root = json.parseToJsonElement(text) as? JsonObject ?: throw UnsupportedFormat(ROOT, "must be a JSON object")
        val version = (root[FORMAT_VERSION_KEY] as? JsonPrimitive)?.intOrNull
        when {
            version == null -> throw UnsupportedFormat(VERSION_PATH, "missing or not an integer")
            version != FORMAT_VERSION -> throw UnsupportedFormat(VERSION_PATH, "unsupported version, expected $FORMAT_VERSION")
        }
        // Decoding from the text (not the tree) keeps absolute paths in kotlinx error messages.
        return json.decodeFromString(DeckFileDto.serializer(), text)
    }

    private fun toDeck(
        file: DeckFileDto,
        origin: Deck.Origin,
    ): DeckParseResult {
        val errors = mutableListOf<ValidationError>()
        val deckId = domainOrNull("$ROOT.deck.id", errors) { DeckId(file.deck.id) } ?: return failure(errors)
        val cards = file.cards.mapIndexed { index, card -> domainOrNull("$ROOT.cards[$index]", errors) { card.toDomain(deckId) } }
        if (errors.isNotEmpty()) return failure(errors)
        val deck =
            domainOrNull(ROOT, errors) {
                with(file.deck) { Deck(deckId, title, description, version, origin, cards.filterNotNull()) }
            }
        return deck?.let(DeckParseResult::Success) ?: failure(errors)
    }

    private fun <T> domainOrNull(
        path: String,
        errors: MutableList<ValidationError>,
        build: () -> T,
    ): T? =
        try {
            build()
        } catch (e: IllegalArgumentException) {
            errors += ValidationError(path, e.message.orEmpty())
            null
        }

    private fun failure(vararg errors: ValidationError) = failure(errors.toList())

    private fun failure(errors: List<ValidationError>) = DeckParseResult.Failure(errors.take(limits.maxErrors))

    private class UnsupportedFormat(
        path: String,
        message: String,
    ) : Exception(message) {
        val error = ValidationError(path, message)
    }

    companion object {
        const val FORMAT_VERSION = 1
        private const val ROOT = "$"
        private const val FORMAT_VERSION_KEY = "formatVersion"
        private const val VERSION_PATH = "$ROOT.$FORMAT_VERSION_KEY"
        private val pathInMessage = Regex("""at (?:path|element): (\$\S*)""")

        private val json =
            Json {
                prettyPrint = true
                explicitNulls = false
            }

        /** kotlinx messages end with the offending location; keep only the first line (no input excerpts). */
        private fun SerializationException.toValidationError(): ValidationError {
            val text = message.orEmpty().lineSequence().first()
            val path = pathInMessage.find(text)?.groupValues?.get(1) ?: ROOT
            return ValidationError(path, text)
        }
    }
}
