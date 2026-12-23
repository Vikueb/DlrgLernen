package de.vikueb.dlrglernen.domain.generation

import de.vikueb.dlrglernen.domain.ai.UntrustedText
import de.vikueb.dlrglernen.domain.format.DeckFileReader
import de.vikueb.dlrglernen.domain.format.DeckFormatLimits
import de.vikueb.dlrglernen.domain.format.WireNames
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardKey
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.Provenance
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The cards read from one AI answer; [rejected] invalid and [duplicates] repeated cards were dropped. */
data class GeneratedCards(
    val cards: List<Card>,
    val rejected: Int,
    val duplicates: Int,
)

/**
 * Reads the AI's answer `{"cards": [...]}` for the deck [deckId]; null if it is not such an object. The answer is
 * untrusted: only the fields the generation may set are taken (never ids, provenance or links), every text is
 * cleaned of invisible characters and trimmed, empty optional fields are dropped, cards and flags get the
 * provenance AI, and each card must then pass the rules of a deck file (an invalid card is dropped and counted, the
 * others stay). Cards repeating a question of [known] cards or of an earlier card in the answer are dropped.
 */
fun readGeneratedCards(
    json: String,
    deckId: DeckId,
    known: Collection<Card> = emptyList(),
): GeneratedCards? {
    val items =
        try {
            ((Json.parseToJsonElement(json) as? JsonObject)?.get("cards") as? JsonArray) ?: return null
        } catch (_: SerializationException) {
            return null
        }
    val seen = known.mapTo(HashSet(), CardKey::of)
    val cards = mutableListOf<Card>()
    var rejected = 0
    var duplicates = 0
    items.forEach { item ->
        val card = (item as? JsonObject)?.let { DeckFileReader(DeckFormatLimits()).readCard(generatedCard(it), deckId) }
        when {
            card == null -> rejected++
            !seen.add(CardKey.of(card)) -> duplicates++
            else -> cards += card
        }
    }
    return GeneratedCards(cards, rejected, duplicates)
}

private val AI = JsonPrimitive(WireNames.wireName(Provenance.AI))
private val REQUIRED_TEXT = setOf("type", "question", "answer")
private val OPTIONAL_TEXT = setOf("explanation", "source")
private val TEXT_LISTS = setOf("options", "tags")

/**
 * The card fields an AI may set, cleaned; anything else is left out, so the reader never sees it. Null in an optional
 * field means it is missing (strict schemas require every field and allow null instead).
 */
private fun generatedCard(card: JsonObject): JsonObject {
    val fields = mutableMapOf<String, JsonElement>("provenance" to AI)
    card.forEach { (key, value) -> if (value !is JsonNull || key in REQUIRED_TEXT) generatedField(fields, key, value) }
    return JsonObject(fields)
}

private fun generatedField(
    fields: MutableMap<String, JsonElement>,
    key: String,
    value: JsonElement,
) {
    when (key) {
        in REQUIRED_TEXT -> fields[key] = clean(value)
        in OPTIONAL_TEXT -> cleanOptional(value)?.let { fields[key] = it }
        in TEXT_LISTS -> fields[key] = cleanList(value, dropEmpty = key == "tags")
        "correct" -> fields[key] = value
        "flags" -> fields[key] = (value as? JsonArray)?.let { flags -> JsonArray(flags.map(::generatedFlag)) } ?: value
    }
}

private fun generatedFlag(flag: JsonElement): JsonElement {
    if (flag !is JsonObject) return flag
    val fields = mutableMapOf<String, JsonElement>("provenance" to AI)
    flag["severity"]?.let { fields["severity"] = clean(it) }
    flag["note"]?.let { fields["note"] = clean(it) }
    flag["reference"]?.takeUnless { it is JsonNull }?.let(::cleanOptional)?.let { fields["reference"] = it }
    return JsonObject(fields)
}

/** A string cleaned and trimmed; other values are left for the reader to reject. */
private fun clean(value: JsonElement): JsonElement =
    if (value is JsonPrimitive && value.isString) JsonPrimitive(UntrustedText.sanitize(value.content).trim()) else value

private fun cleanOptional(value: JsonElement): JsonElement? =
    clean(value).takeUnless {
        it is JsonPrimitive && it.isString &&
            it.content.isEmpty()
    }

private fun cleanList(
    value: JsonElement,
    dropEmpty: Boolean,
): JsonElement {
    if (value !is JsonArray) return value
    val items = value.map(::clean)
    return JsonArray(if (dropEmpty) items.filterNot { it is JsonPrimitive && it.isString && it.content.isEmpty() } else items)
}
