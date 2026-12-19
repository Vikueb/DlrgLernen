package de.vikueb.dlrglernen.domain.format

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import org.junit.Test

class DeckFormatTest {
    private val format = DeckFormat()
    private val deckId = DeckId("san-a")

    private val validJson =
        """
        {
          "formatVersion": 1,
          "deck": { "id": "san-a", "title": "San A", "description": "Sanitätsausbildung A", "version": 3 },
          "cards": [
            {
              "id": "san-a-001", "type": "qa", "question": "Wie tief wird gedrückt?", "answer": "4-5 cm",
              "source": "Kapitel 4, S. 32", "tags": ["HLW"],
              "flags": [{ "severity": "warning", "note": "Heute 5-6 cm", "reference": "ERC-Leitlinien 2025" }]
            },
            { "type": "mc", "question": "Notruf?", "options": ["110", "112"], "correct": [1], "explanation": "EU-weit" }
          ]
        }
        """.trimIndent()

    private val expectedDeck =
        Deck(
            id = deckId,
            title = "San A",
            description = "Sanitätsausbildung A",
            version = 3,
            origin = Deck.Origin.USER,
            cards =
                listOf(
                    Card(
                        id = CardId("san-a-001"),
                        deckId = deckId,
                        content = QuestionAnswer("Wie tief wird gedrückt?", "4-5 cm"),
                        sourceReference = "Kapitel 4, S. 32",
                        tags = listOf("HLW"),
                        contentFlags = listOf(ContentFlag(ContentFlag.Severity.WARNING, "Heute 5-6 cm", "ERC-Leitlinien 2025")),
                    ),
                    Card(null, deckId, MultipleChoice("Notruf?", listOf("110", "112"), setOf(1), "EU-weit")),
                ),
        )

    @Test
    fun decodesValidDeck() {
        assertThat(format.decode(validJson, Deck.Origin.USER)).isEqualTo(DeckParseResult.Success(expectedDeck))
    }

    @Test
    fun encodeThenDecodeRoundTripsAndSkipsArchivedCards() {
        val archived = Card(CardId("old"), deckId, QuestionAnswer("Alt?", "alt"), archived = true)
        val json = format.encode(expectedDeck.copy(origin = Deck.Origin.BUNDLED, cards = expectedDeck.cards + archived))

        assertThat(json).contains("\"formatVersion\": 1")
        assertThat(json).doesNotContain("Alt?")
        assertThat(
            format.decode(json, Deck.Origin.BUNDLED),
        ).isEqualTo(DeckParseResult.Success(expectedDeck.copy(origin = Deck.Origin.BUNDLED)))
    }

    @Test
    fun rejectsMalformedJsonAndNonObjectRoot() {
        assertThat(errorsOf("{ not json").single().path).isEqualTo("$")
        assertThat(errorsOf("[1, 2]").single().path).isEqualTo("$")
    }

    @Test
    fun rejectsMissingOrUnsupportedFormatVersion() {
        assertThat(errorsOf("""{"deck": {}}""")).containsExactly(ValidationError("$.formatVersion", "missing or not an integer"))
        assertThat(errorsOf(validJson.replace("\"formatVersion\": 1", "\"formatVersion\": 2")).single().path).isEqualTo("$.formatVersion")
    }

    @Test
    fun reportsSchemaViolationsWithPath() {
        val errors = errorsOf(validJson.replace("\"question\": \"Notruf?\",", ""))
        assertThat(errors.single().path).isEqualTo("$.cards[1]")
        assertThat(errors.single().message).contains("question")
        assertThat(errorsOf(validJson.replace("\"tags\"", "\"unknown\"")).single().path).isEqualTo("$.cards[0]")
        assertThat(errorsOf(validJson.replace("\"version\": 3", "\"version\": \"drei\"")).single().path).isEqualTo("$.deck.version")
    }

    @Test
    fun reportsDomainInvariantViolationsPerCard() {
        val json =
            validJson
                .replace("\"Wie tief wird gedrückt?\"", "\"  \"")
                .replace("\"correct\": [1]", "\"correct\": [5]")
        val errors = errorsOf(json)
        assertThat(errors.map { it.path }).containsExactly("$.cards[0]", "$.cards[1]").inOrder()
        assertThat(errors[0].message).contains("question")
    }

    @Test
    fun rejectsUnknownTypeMissingAnswerAndUnknownSeverity() {
        assertThat(errorsOf(validJson.replace("\"type\": \"mc\"", "\"type\": \"essay\"")).single().path).isEqualTo("$.cards[1]")
        assertThat(errorsOf(validJson.replace("\"answer\": \"4-5 cm\",", "")).single().message).contains("answer")
        assertThat(errorsOf(validJson.replace("\"type\": \"mc\"", "\"type\": \"qa\"")).single().message).contains("answer")
        assertThat(errorsOf(validJson.replace("\"type\": \"qa\"", "\"type\": \"mc\"")).single().message).contains("options")
        assertThat(errorsOf(validJson.replace("\"warning\"", "\"critical\"")).single().path).isEqualTo("$.cards[0]")
    }

    @Test
    fun rejectsDeckLevelViolations() {
        assertThat(errorsOf(validJson.replace("\"type\": \"mc\"", "\"id\": \"san-a-001\", \"type\": \"mc\"")).single().path).isEqualTo("$")
        assertThat(errorsOf(validJson.replace("\"title\": \"San A\"", "\"title\": \"\"")).single().path).isEqualTo("$")
        assertThat(errorsOf(validJson.replace("\"id\": \"san-a\"", "\"id\": \" \"")).single().path).isEqualTo("$.deck.id")
    }

    @Test
    fun enforcesLimits() {
        val tight =
            DeckFormat(
                DeckFormatLimits(maxQuestionLength = 5, maxTags = 0, maxFlags = 0, maxOptions = 1, maxTextLength = 4),
            )
        val errors = (tight.decode(validJson, Deck.Origin.USER) as DeckParseResult.Failure).errors
        assertThat(errors.map { it.path }).containsAtLeast(
            "$.cards[0].question",
            "$.cards[0].tags",
            "$.cards[0].flags",
            "$.cards[1].options",
            "$.deck.description",
        )
    }

    @Test
    fun tooManyCardsIsReportedWithoutCheckingEachCard() {
        val result = DeckFormat(DeckFormatLimits(maxCards = 1, maxQuestionLength = 1)).decode(validJson, Deck.Origin.USER)
        assertThat(result).isEqualTo(DeckParseResult.Failure(listOf(ValidationError("$.cards", "must contain at most 1 entries"))))
    }

    @Test
    fun enforcesFieldLimitsOfNestedValues() {
        val tight = DeckFormat(DeckFormatLimits(maxShortTextLength = 2, maxTextLength = 5))
        val paths = ((tight.decode(validJson, Deck.Origin.USER)) as DeckParseResult.Failure).errors.map { it.path }
        assertThat(paths).containsAtLeast(
            "$.deck.id",
            "$.cards[0].id",
            "$.cards[0].answer",
            "$.cards[0].source",
            "$.cards[0].tags[0]",
            "$.cards[0].flags[0].note",
            "$.cards[0].flags[0].reference",
            "$.cards[1].options[0]",
            "$.cards[1].explanation",
        )
    }

    @Test
    fun rejectsOversizedInputBeforeParsing() {
        val errors =
            (
                DeckFormat(
                    DeckFormatLimits(maxInputLength = 10),
                ).decode(validJson, Deck.Origin.USER) as DeckParseResult.Failure
            ).errors
        assertThat(errors.single().path).isEqualTo("$")
    }

    @Test
    fun deeplyNestedInputFailsGracefully() {
        val depth = 100_000
        assertThat(errorsOf("[".repeat(depth) + "]".repeat(depth))).isNotEmpty()
        assertThat(
            errorsOf(validJson.replace("\"version\": 3", "\"version\": 3, \"x\": ${"[".repeat(depth) + "]".repeat(depth)}")),
        ).isNotEmpty()
    }

    @Test
    fun capsNumberOfReportedErrors() {
        val cards = List(150) { """{ "type": "qa", "question": " ", "answer": "a" }""" }.joinToString(",")
        val json = """{ "formatVersion": 1, "deck": { "id": "d", "title": "t", "version": 1 }, "cards": [$cards] }"""
        assertThat(errorsOf(json)).hasSize(DeckFormatLimits().maxErrors)
    }

    private fun errorsOf(json: String): List<ValidationError> {
        val result = format.decode(json, Deck.Origin.USER)
        assertThat(result).isInstanceOf(DeckParseResult.Failure::class.java)
        return (result as DeckParseResult.Failure).errors
    }
}
