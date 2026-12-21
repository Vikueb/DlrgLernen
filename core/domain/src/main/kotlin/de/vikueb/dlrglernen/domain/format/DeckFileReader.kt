package de.vikueb.dlrglernen.domain.format

import de.vikueb.dlrglernen.domain.format.WireNames.TYPE_MC
import de.vikueb.dlrglernen.domain.format.WireNames.TYPE_QA
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardContent
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.CardLimits
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.SourceLink
import de.vikueb.dlrglernen.domain.model.TextField
import de.vikueb.dlrglernen.domain.model.ValidationCode
import de.vikueb.dlrglernen.domain.model.ValidationCode.DUPLICATE_ID
import de.vikueb.dlrglernen.domain.model.ValidationCode.DUPLICATE_INDEX
import de.vikueb.dlrglernen.domain.model.ValidationCode.DUPLICATE_QUESTION
import de.vikueb.dlrglernen.domain.model.ValidationCode.INVALID_ID
import de.vikueb.dlrglernen.domain.model.ValidationCode.INVALID_INDEX
import de.vikueb.dlrglernen.domain.model.ValidationCode.NOT_ALLOWED_FOR_TYPE
import de.vikueb.dlrglernen.domain.model.ValidationCode.NOT_ONE_OF
import de.vikueb.dlrglernen.domain.model.ValidationCode.REQUIRED
import de.vikueb.dlrglernen.domain.model.ValidationCode.TOO_FEW
import de.vikueb.dlrglernen.domain.model.ValidationCode.TOO_MANY
import de.vikueb.dlrglernen.domain.model.ValidationCode.UNKNOWN_FIELD
import de.vikueb.dlrglernen.domain.model.ValidationCode.UNSUPPORTED_VERSION
import de.vikueb.dlrglernen.domain.model.ValidationCode.WRONG_TYPE
import de.vikueb.dlrglernen.domain.model.Violation
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlin.enums.EnumEntries

/**
 * Reads a parsed deck file in one validation pass, collecting every error with its path. Field rules come
 * from the domain ([TextField], [CardLimits], id patterns), so a successfully read file always forms a valid
 * [ImportedDeck]. Missing card ids are derived from deck id and question ([CardId.derive]).
 */
internal class DeckFileReader(
    private val limits: DeckFormatLimits,
) {
    private val errors = mutableListOf<ValidationError>()

    fun read(root: JsonElement): DeckParseResult {
        val file = asObject("$", root) ?: return failure()
        if (!supportedVersion(file["formatVersion"])) return failure()
        checkFields("$", file, WireNames.ROOT_FIELDS)
        val meta = asObject("$.deck", file["deck"])
        meta?.let { checkFields("$.deck", it, WireNames.DECK_FIELDS) }
        val deckId = meta?.let { id("$.deck.id", it["id"], DeckId.PATTERN, ::DeckId) }
        val title = meta?.let { text("$.deck.title", it["title"], TextField.TITLE) }
        val description = meta?.get("description")?.let { text("$.deck.description", it, TextField.DESCRIPTION) } ?: ""
        val version =
            meta
                ?.let {
                    int("$.deck.version", it["version"])
                }?.takeIf { check(it >= 1, "$.deck.version", NOT_ONE_OF, "must be at least 1") }
        val category = meta?.get("category")?.let { string("$.deck.category", it) }
        val cards = cards(file["cards"], deckId ?: PLACEHOLDER_DECK)
        if (errors.isNotEmpty() || deckId == null || title == null || version == null || cards == null) return failure()
        return DeckParseResult.Success(ImportedDeck(deckId, title, description, version, cards, category(category)))
    }

    private fun supportedVersion(element: JsonElement?): Boolean {
        val version = int("$.formatVersion", element) ?: return false
        return check(
            version in 1..DeckFormat.FORMAT_VERSION,
            "$.formatVersion",
            UNSUPPORTED_VERSION,
            "unsupported version, supported: 1..${DeckFormat.FORMAT_VERSION}",
        )
    }

    private fun cards(
        element: JsonElement?,
        deckId: DeckId,
    ): List<Card>? {
        val array = array("$.cards", element, limits.maxCards) ?: return null
        val read = array.mapIndexed { index, card -> card("$.cards[$index]", card, deckId) }
        val seen = HashSet<CardId>()
        read.forEachIndexed { index, card ->
            if (card != null && !seen.add(card.card.id)) {
                if (card.derivedId) {
                    error("$.cards[$index].question", DUPLICATE_QUESTION, "duplicate question (cards without id need distinct questions)")
                } else {
                    error("$.cards[$index].id", DUPLICATE_ID, "duplicate id")
                }
            }
        }
        return read.map { it?.card ?: return null }
    }

    private fun card(
        path: String,
        element: JsonElement,
        deckId: DeckId,
    ): ReadCard? {
        val card = asObject(path, element) ?: return null
        val errorsBefore = errors.size
        val type =
            string(
                "$path.type",
                card["type"],
            )?.takeIf { check(it in WireNames.CARD_TYPES, "$path.type", NOT_ONE_OF, oneOf(WireNames.CARD_TYPES)) }
        val allowedFields =
            when (type) {
                TYPE_QA -> WireNames.QA_FIELDS
                TYPE_MC -> WireNames.MC_FIELDS
                else -> WireNames.CARD_FIELDS
            }
        checkFields(path, card, allowedFields, known = WireNames.CARD_FIELDS)
        val question = text("$path.question", card["question"], TextField.QUESTION)
        val content =
            when (type) {
                TYPE_QA -> questionAnswer(path, card, question)
                TYPE_MC -> multipleChoice(path, card, question)
                else -> null
            }
        val provenance = enum("$path.provenance", card["provenance"], Provenance.entries)
        val source = card["source"]?.let { text("$path.source", it, TextField.SOURCE) }
        val tags = card["tags"]?.let { tags -> list("$path.tags", tags, CardLimits.MAX_TAGS) { p, e -> text(p, e, TextField.TAG) } }
        val flags = card["flags"]?.let { flags -> list("$path.flags", flags, CardLimits.MAX_FLAGS, ::flag) }
        val explicitId = card["id"]?.let { id("$path.id", it, CardId.PATTERN, ::CardId) }
        if (errors.size > errorsBefore || content == null || provenance == null) return null
        return ReadCard(
            card =
                Card(
                    id = explicitId ?: CardId.derive(deckId, content.question),
                    content = content,
                    provenance = provenance,
                    sourceReference = source,
                    tags = tags.orEmpty(),
                    contentFlags = flags.orEmpty(),
                ),
            derivedId = explicitId == null,
        )
    }

    private fun questionAnswer(
        path: String,
        card: JsonObject,
        question: String?,
    ): CardContent? {
        val answer = text("$path.answer", card["answer"], TextField.ANSWER)
        return if (question != null && answer != null) QuestionAnswer(question, answer) else null
    }

    private fun multipleChoice(
        path: String,
        card: JsonObject,
        question: String?,
    ): CardContent? {
        val options =
            list("$path.options", card["options"], CardLimits.MAX_OPTIONS) { p, e -> text(p, e, TextField.OPTION) }
                ?.takeIf {
                    check(
                        it.size >= CardLimits.MIN_OPTIONS,
                        "$path.options",
                        TOO_FEW,
                        "must contain at least ${CardLimits.MIN_OPTIONS} entries",
                    )
                }
        val correct =
            list("$path.correct", card["correct"], CardLimits.MAX_OPTIONS, ::int)
                ?.takeIf { check(it.isNotEmpty(), "$path.correct", TOO_FEW, "must not be empty") }
                ?.takeIf { correctIndicesValid("$path.correct", it, options?.size) }
        val explanation = card["explanation"]?.let { text("$path.explanation", it, TextField.EXPLANATION) }
        return if (question != null && options != null &&
            correct != null
        ) {
            MultipleChoice(question, options, correct.toSet(), explanation)
        } else {
            null
        }
    }

    private fun correctIndicesValid(
        path: String,
        indices: List<Int>,
        optionCount: Int?,
    ): Boolean =
        indices
            .mapIndexed { i, index ->
                when {
                    index < 0 || (optionCount != null && index >= optionCount) -> {
                        check(
                            false,
                            "$path[$i]",
                            INVALID_INDEX,
                            "must be the index of an option",
                        )
                    }

                    indices.indexOf(index) < i -> {
                        check(false, "$path[$i]", DUPLICATE_INDEX, "duplicate index")
                    }

                    else -> {
                        true
                    }
                }
            }.all { it }

    private fun flag(
        path: String,
        element: JsonElement,
    ): ContentFlag? {
        val flag = asObject(path, element) ?: return null
        val errorsBefore = errors.size
        checkFields(path, flag, WireNames.FLAG_FIELDS)
        val severity = enum("$path.severity", flag["severity"], ContentFlag.Severity.entries)
        val note = text("$path.note", flag["note"], TextField.FLAG_NOTE)
        val provenance = enum("$path.provenance", flag["provenance"], Provenance.entries)
        val reference = flag["reference"]?.let { text("$path.reference", it, TextField.FLAG_REFERENCE) }
        val links = flag["links"]?.let { links -> list("$path.links", links, CardLimits.MAX_FLAG_LINKS, ::link) }
        if (errors.size > errorsBefore || severity == null || note == null || provenance == null) return null
        return ContentFlag(severity, note, provenance, reference, links.orEmpty())
    }

    private fun link(
        path: String,
        element: JsonElement,
    ): SourceLink? =
        string(path, element)
            ?.takeIf { url -> valid(path, SourceLink.violation(url)) }
            ?.let(::SourceLink)

    private fun checkFields(
        path: String,
        obj: JsonObject,
        allowed: Set<String>,
        known: Set<String> = allowed,
    ) = obj.keys.filterNot { it in allowed }.forEach { key ->
        if (key in known) {
            error("$path.$key", NOT_ALLOWED_FOR_TYPE, "not allowed for this card type")
        } else {
            error(path, UNKNOWN_FIELD, "unknown field ${quoted(key)}")
        }
    }

    private fun <T> id(
        path: String,
        element: JsonElement?,
        pattern: Regex,
        create: (String) -> T,
    ): T? = string(path, element)?.takeIf { check(pattern.matches(it), path, INVALID_ID, "must match ${pattern.pattern}") }?.let(create)

    private fun text(
        path: String,
        element: JsonElement?,
        field: TextField,
    ): String? = string(path, element)?.takeIf { valid(path, field.violation(it)) }

    private fun <E : Enum<E>> enum(
        path: String,
        element: JsonElement?,
        entries: EnumEntries<E>,
    ): E? {
        val names = entries.map(WireNames::wireName)
        return string(path, element)?.let { value ->
            entries.getOrNull(names.indexOf(value)).also { check(it != null, path, NOT_ONE_OF, oneOf(names)) }
        }
    }

    private fun string(
        path: String,
        element: JsonElement?,
    ): String? = primitive(path, element, "must be a string") { it.takeIf(JsonPrimitive::isString)?.content }

    private fun int(
        path: String,
        element: JsonElement?,
    ): Int? = primitive(path, element, "must be an integer") { it.takeUnless(JsonPrimitive::isString)?.intOrNull }

    private fun <T> primitive(
        path: String,
        element: JsonElement?,
        typeError: String,
        value: (JsonPrimitive) -> T?,
    ): T? {
        if (element == null) return null.also { error(path, REQUIRED, "is required") }
        return (element as? JsonPrimitive)?.let(value).also { check(it != null, path, WRONG_TYPE, typeError) }
    }

    private fun <T : Any> list(
        path: String,
        element: JsonElement?,
        maxSize: Int,
        item: (String, JsonElement) -> T?,
    ): List<T>? {
        val array = array(path, element, maxSize) ?: return null
        val items = array.mapIndexed { index, e -> item("$path[$index]", e) }
        return items.map { it ?: return null }
    }

    private fun array(
        path: String,
        element: JsonElement?,
        maxSize: Int,
    ): JsonArray? {
        if (element == null) return null.also { error(path, REQUIRED, "is required") }
        val array = (element as? JsonArray).also { check(it != null, path, WRONG_TYPE, "must be an array") } ?: return null
        return array.takeIf { check(it.size <= maxSize, path, TOO_MANY, "must contain at most $maxSize entries") }
    }

    private fun asObject(
        path: String,
        element: JsonElement?,
    ): JsonObject? {
        if (element == null) return null.also { error(path, REQUIRED, "is required") }
        return (element as? JsonObject).also { check(it != null, path, WRONG_TYPE, "must be an object") }
    }

    /** Records [message] at [path] unless [condition] holds; returns [condition]. */
    private fun check(
        condition: Boolean,
        path: String,
        code: ValidationCode,
        message: String,
    ): Boolean = condition.also { if (!it) error(path, code, message) }

    /** Records [violation] at [path], if any; returns whether the value is valid. */
    private fun valid(
        path: String,
        violation: Violation?,
    ): Boolean = (violation == null).also { violation?.let { error(path, it.code, it.message) } }

    private fun error(
        path: String,
        code: ValidationCode,
        message: String,
    ) {
        errors += ValidationError(path, code, message)
    }

    private fun failure() = DeckParseResult.Failure(errors.take(limits.maxErrors))

    private data class ReadCard(
        val card: Card,
        val derivedId: Boolean,
    )

    private companion object {
        /** Stands in for an invalid deck id so cards can still be validated; the result is a failure anyway. */
        val PLACEHOLDER_DECK = DeckId("deck")
        const val MAX_QUOTED = 40

        /** Unknown categories (e.g. from a newer app) are not an error: the deck is shown under "Sonstiges". */
        fun category(value: String?) = DeckCategory.entries.find { WireNames.wireName(it) == value } ?: DeckCategory.SONSTIGES

        fun oneOf(names: List<String>) = "must be one of ${names.joinToString { "\"$it\"" }}"

        /** A short, escaped excerpt of untrusted text for error messages. */
        fun quoted(value: String): String {
            val excerpt =
                value.take(MAX_QUOTED).map { if (it.isLetterOrDigit() || it in " ._-") it.toString() else "\\u%04x".format(it.code) }
            return "\"${excerpt.joinToString("")}${if (value.length > MAX_QUOTED) "…" else ""}\""
        }
    }
}
