package de.vikueb.dlrglernen.domain.format

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.CardLimits
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.PASS_PERCENT_RANGE
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.SourceLink
import de.vikueb.dlrglernen.domain.model.TextField
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.io.File

/** Guards docs/deck-format.schema.json against drifting from the limits enforced in code. */
class DeckFormatSchemaTest {
    private val schema = Json.parseToJsonElement(File(checkNotNull(System.getProperty("deckSchema"))).readText()).jsonObject
    private val deck = schema.at("properties", "deck", "properties")
    private val card = schema.at("\$defs", "card", "properties")
    private val flag = schema.at("\$defs", "contentFlag", "properties")

    @Test
    fun textLengthsMatchTextFieldRules() {
        val schemaFields =
            mapOf(
                TextField.TITLE to deck.at("title"),
                TextField.DESCRIPTION to deck.at("description"),
                TextField.QUESTION to card.at("question"),
                TextField.ANSWER to card.at("answer"),
                TextField.OPTION to card.at("options", "items"),
                TextField.EXPLANATION to card.at("explanation"),
                TextField.SOURCE to card.at("source"),
                TextField.TAG to card.at("tags", "items"),
                TextField.FLAG_NOTE to flag.at("note"),
                TextField.FLAG_REFERENCE to flag.at("reference"),
            )
        assertThat(schemaFields.keys).containsExactlyElementsIn(TextField.entries)
        schemaFields.forEach { (field, node) -> assertThat(node.int("maxLength")).isEqualTo(field.maxLength) }
    }

    @Test
    fun countsMatchLimits() {
        assertThat(schema.at("properties", "cards").int("maxItems")).isEqualTo(DeckFormatLimits().maxCards)
        assertThat(card.at("options").int("minItems")).isEqualTo(CardLimits.MIN_OPTIONS)
        assertThat(card.at("options").int("maxItems")).isEqualTo(CardLimits.MAX_OPTIONS)
        assertThat(card.at("correct").int("maxItems")).isEqualTo(CardLimits.MAX_OPTIONS)
        assertThat(card.at("tags").int("maxItems")).isEqualTo(CardLimits.MAX_TAGS)
        assertThat(card.at("flags").int("maxItems")).isEqualTo(CardLimits.MAX_FLAGS)
        assertThat(flag.at("links").int("maxItems")).isEqualTo(CardLimits.MAX_FLAG_LINKS)
        assertThat(flag.at("links", "items").int("maxLength")).isEqualTo(SourceLink.MAX_LENGTH)
    }

    @Test
    fun versionsIdsAndEnumsMatchCode() {
        assertThat(schema.at("properties", "formatVersion").int("maximum")).isEqualTo(DeckFormat.FORMAT_VERSION)
        assertThat(deck.at("id").string("pattern")).isEqualTo("^${DeckId.PATTERN.pattern}$")
        assertThat(card.at("id").string("pattern")).isEqualTo("^${CardId.PATTERN.pattern}$")
        assertThat(deck.at("passPercent").int("minimum")).isEqualTo(PASS_PERCENT_RANGE.first)
        assertThat(deck.at("passPercent").int("maximum")).isEqualTo(PASS_PERCENT_RANGE.last)
        assertThat(deck.at("category").enum()).containsExactlyElementsIn(DeckCategory.entries.map(WireNames::wireName))
        assertThat(card.at("type").enum()).containsExactlyElementsIn(WireNames.CARD_TYPES)
        assertThat(schema.at("\$defs", "provenance").enum()).containsExactlyElementsIn(Provenance.entries.map(WireNames::wireName))
        assertThat(flag.at("severity").enum()).containsExactlyElementsIn(ContentFlag.Severity.entries.map(WireNames::wireName))
    }

    @Test
    fun objectFieldsMatchWireFormat() {
        assertThat(schema.at("properties").keys).isEqualTo(WireNames.ROOT_FIELDS)
        assertThat(deck.keys).isEqualTo(WireNames.DECK_FIELDS)
        assertThat(card.keys).isEqualTo(WireNames.CARD_FIELDS)
        assertThat(flag.keys).isEqualTo(WireNames.FLAG_FIELDS)
    }

    private fun JsonObject.at(vararg keys: String): JsonObject = keys.fold(this) { node, key -> node.getValue(key).jsonObject }

    private fun JsonObject.int(key: String) = getValue(key).jsonPrimitive.int

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content

    private fun JsonObject.enum() = getValue("enum").jsonArray.map(JsonElement::jsonPrimitive).map { it.content }
}
