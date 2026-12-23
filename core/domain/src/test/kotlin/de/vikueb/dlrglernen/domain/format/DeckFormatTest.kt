package de.vikueb.dlrglernen.domain.format

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.MergeSummary
import de.vikueb.dlrglernen.domain.merge.mergeDeck
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.CardLimits
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.SourceLink
import de.vikueb.dlrglernen.domain.model.TextField
import de.vikueb.dlrglernen.domain.model.ValidationCode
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
              "provenance": "author", "source": "Kapitel 4, S. 32", "tags": ["HLW"],
              "flags": [{ "severity": "warning", "note": "Heute 5-6 cm", "provenance": "ai", "reference": "ERC-Leitlinien 2025",
                          "links": ["https://doi.org/10.1016/j.resuscitation.2025.110752"] }]
            },
            {
              "type": "mc", "question": "Notruf?", "options": ["110", "112"], "correct": [1], "explanation": "EU-weit",
              "provenance": "user"
            }
          ]
        }
        """.trimIndent()

    private val expectedDeck =
        ImportedDeck(
            id = deckId,
            title = "San A",
            description = "Sanitätsausbildung A",
            version = 3,
            cards =
                listOf(
                    Card(
                        id = CardId("san-a-001"),
                        content = QuestionAnswer("Wie tief wird gedrückt?", "4-5 cm"),
                        provenance = Provenance.AUTHOR,
                        sourceReference = "Kapitel 4, S. 32",
                        tags = listOf("HLW"),
                        contentFlags =
                            listOf(
                                ContentFlag(
                                    ContentFlag.Severity.WARNING,
                                    "Heute 5-6 cm",
                                    Provenance.AI,
                                    "ERC-Leitlinien 2025",
                                    listOf(SourceLink("https://doi.org/10.1016/j.resuscitation.2025.110752")),
                                ),
                            ),
                    ),
                    Card(
                        id = CardId.derive(deckId, "Notruf?"),
                        content = MultipleChoice("Notruf?", listOf("110", "112"), setOf(1), "EU-weit"),
                        provenance = Provenance.USER,
                    ),
                ),
        )

    @Test
    fun decodesValidDeckDerivingMissingIds() {
        assertThat(format.decode(validJson)).isEqualTo(DeckParseResult.Success(expectedDeck))
    }

    @Test
    fun encodeThenDecodeRoundTripsAndSkipsArchivedCards() {
        val archived = Card(CardId("old"), QuestionAnswer("Alt?", "alt"), Provenance.AUTHOR, archived = true)
        val json = encoded(stored(expectedDeck, extra = listOf(archived)))

        assertThat(json).contains("\"formatVersion\": 1")
        assertThat(json).doesNotContain("Alt?")
        assertThat(format.decode(json)).isEqualTo(DeckParseResult.Success(expectedDeck))
    }

    @Test
    fun anExportedDeckUpdatedFromItsOwnFileHasNoChanges() {
        val archived = Card(CardId("old"), QuestionAnswer("Alt?", "alt"), Provenance.AUTHOR, archived = true)
        val deck = stored(expectedDeck, extra = listOf(archived)).copy(category = DeckCategory.EINSATZ)
        val imported = (format.decode(encoded(deck)) as DeckParseResult.Success).deck

        val result = mergeDeck(deck, imported, ImportStrategy.UPDATE, imported.version)

        assertThat(result.summary).isEqualTo(MergeSummary(added = 0, updated = 0, unchanged = 2, archived = 0, removed = 0))
        assertThat(result.deck).isEqualTo(deck)
    }

    @Test
    fun readsTheDeckCategoryAndRoundTripsIt() {
        val json = validJson.replace("\"version\": 3", "\"version\": 3, \"category\": \"sanitaetswesen\"")
        val deck = (format.decode(json) as DeckParseResult.Success).deck

        assertThat(deck.category).isEqualTo(DeckCategory.SANITAETSWESEN)
        assertThat(encoded(stored(deck))).contains("\"category\": \"sanitaetswesen\"")
        assertThat(format.decode(encoded(stored(deck)))).isEqualTo(DeckParseResult.Success(deck))
    }

    @Test
    fun aMissingOrUnknownCategoryMeansOther() {
        assertThat((format.decode(validJson) as DeckParseResult.Success).deck.category).isEqualTo(DeckCategory.SONSTIGES)
        val unknown = validJson.replace("\"version\": 3", "\"version\": 3, \"category\": \"tauchen\"")
        assertThat((format.decode(unknown) as DeckParseResult.Success).deck.category).isEqualTo(DeckCategory.SONSTIGES)
    }

    @Test
    fun aCategoryMustBeAString() {
        assertThat(errorsOf(validJson.replace("\"version\": 3", "\"version\": 3, \"category\": 1")))
            .containsExactly(ValidationError("$.deck.category", ValidationCode.WRONG_TYPE, "must be a string"))
    }

    @Test
    fun roundTripsCardsAtEveryLimit() {
        fun text(field: TextField) = ("\"\\\n\täö🚑<&>" + "x".repeat(field.maxLength)).take(field.maxLength)
        val link = SourceLink("https://example.org/" + "a".repeat(SourceLink.MAX_LENGTH - "https://example.org/".length))
        val flag =
            ContentFlag(
                ContentFlag.Severity.INFO,
                text(TextField.FLAG_NOTE),
                Provenance.AI,
                text(TextField.FLAG_REFERENCE),
                List(CardLimits.MAX_FLAG_LINKS) { link },
            )
        val common =
            Card(
                id = CardId("i".repeat(100)),
                content = QuestionAnswer(text(TextField.QUESTION), text(TextField.ANSWER)),
                provenance = Provenance.AI,
                sourceReference = text(TextField.SOURCE),
                tags = List(CardLimits.MAX_TAGS) { text(TextField.TAG).dropLast(2) + it.toString().padStart(2, '0') },
                contentFlags = List(CardLimits.MAX_FLAGS) { flag },
            )
        val mc =
            common.copy(
                id = CardId("m".repeat(100)),
                content =
                    MultipleChoice(
                        question = text(TextField.QUESTION).dropLast(1) + "?",
                        options = List(CardLimits.MAX_OPTIONS) { text(TextField.OPTION).dropLast(1) + it },
                        correctIndices = (0 until CardLimits.MAX_OPTIONS).toSet(),
                        explanation = text(TextField.EXPLANATION),
                    ),
            )
        val deck =
            ImportedDeck(DeckId("d".repeat(64)), text(TextField.TITLE), text(TextField.DESCRIPTION), Int.MAX_VALUE, listOf(common, mc))

        // A deck of two cards at every limit also fits the pre-scan's value budget for two cards.
        val twoCards = DeckFormat(DeckFormatLimits(maxCards = 2))
        assertThat(twoCards.decode(encoded(stored(deck)))).isEqualTo(DeckParseResult.Success(deck))
    }

    @Test
    fun roundTripsTheMaximumNumberOfCards() {
        val cards = List(DeckFormatLimits().maxCards) { Card(CardId("c$it"), QuestionAnswer("Frage $it?", "Antwort"), Provenance.AUTHOR) }
        val deck = ImportedDeck(deckId, "Groß", "", 1, cards)
        assertThat(format.decode(encoded(stored(deck)))).isEqualTo(DeckParseResult.Success(deck))
    }

    @Test
    fun encodeRejectsDecksThatCouldNotBeImportedAgain() {
        val cards =
            List(3) { Card(CardId("c$it"), QuestionAnswer("Frage $it?", "a".repeat(TextField.ANSWER.maxLength)), Provenance.AUTHOR) }
        val deck = stored(ImportedDeck(deckId, "t", "", 1, cards))

        assertThat(
            DeckFormat(DeckFormatLimits(maxCards = 2)).encode(deck),
        ).isEqualTo(DeckEncodeResult.TooManyCards(count = 3, maxCards = 2))
        val tooLarge = DeckFormat(DeckFormatLimits(maxInputBytes = 10_000)).encode(deck)
        assertThat(tooLarge).isInstanceOf(DeckEncodeResult.TooLarge::class.java)
        assertThat((tooLarge as DeckEncodeResult.TooLarge).maxBytes).isEqualTo(10_000)
    }

    @Test
    fun rejectsMalformedJsonNonObjectRootAndOversizedInput() {
        assertThat(errorsOf("{ not json")).containsExactly(ValidationError("$", ValidationCode.NOT_JSON, "is not valid JSON"))
        assertThat(errorsOf("[1, 2]")).containsExactly(ValidationError("$", ValidationCode.WRONG_TYPE, "must be an object"))
        val small = DeckFormat(DeckFormatLimits(maxInputBytes = 20))
        assertThat(
            small.decode("\"" + "ä".repeat(10) + "\""),
        ).isEqualTo(failure("$", ValidationCode.TOO_LARGE, "must be at most 20 bytes (UTF-8)"))
        assertThat(small.decode("x".repeat(21))).isEqualTo(failure("$", ValidationCode.TOO_LARGE, "must be at most 20 bytes (UTF-8)"))
    }

    @Test
    fun rejectsMissingQuotedOrUnsupportedFormatVersionWithoutFurtherChecks() {
        assertThat(errorsOf("""{"deck": 1}""")).containsExactly(ValidationError("$.formatVersion", ValidationCode.REQUIRED, "is required"))
        assertThat(errorsOf(validJson.replace("\"formatVersion\": 1", "\"formatVersion\": \"1\"")))
            .containsExactly(ValidationError("$.formatVersion", ValidationCode.WRONG_TYPE, "must be an integer"))
        assertThat(errorsOf(validJson.replace("\"formatVersion\": 1", "\"formatVersion\": 2")))
            .containsExactly(ValidationError("$.formatVersion", ValidationCode.UNSUPPORTED_VERSION, "unsupported version, supported: 1..1"))
    }

    @Test
    fun reportsDeckErrorsWithPreciseFieldPaths() {
        assertThat(errorsOf(validJson.replace("\"version\": 3", "\"version\": \"3\"")))
            .containsExactly(ValidationError("$.deck.version", ValidationCode.WRONG_TYPE, "must be an integer"))
        assertThat(errorsOf(validJson.replace("\"version\": 3", "\"version\": 0")))
            .containsExactly(ValidationError("$.deck.version", ValidationCode.NOT_ONE_OF, "must be at least 1"))
        assertThat(errorsOf(validJson.replace("\"id\": \"san-a\"", "\"id\": \"san a\""))).containsExactly(
            ValidationError("$.deck.id", ValidationCode.INVALID_ID, "must match ${DeckId.PATTERN.pattern}"),
        )
        assertThat(errorsOf(validJson.replace("\"title\": \"San A\"", "\"title\": \" \"")))
            .containsExactly(ValidationError("$.deck.title", ValidationCode.BLANK, "must not be blank"))
        assertThat(errorsOf(validJson.replace("\"deck\": {", "\"deck\": { \"extra\": true,")))
            .containsExactly(ValidationError("$.deck", ValidationCode.UNKNOWN_FIELD, "unknown field \"extra\""))
    }

    @Test
    fun reportsCardErrorsWithPreciseFieldPathsInOnePass() {
        val json =
            validJson
                .replace("\"Wie tief wird gedrückt?\"", "\"  \"")
                .replace("\"4-5 cm\"", "\"4-5\\u202Ecm\"")
                .replace("\"correct\": [1]", "\"correct\": [1, 5, 1]")
                .replace("\"warning\"", "\"critical\"")
                .replace("\"provenance\": \"user\"", "\"provenance\": \"USER\"")
        assertThat(errorsOf(json))
            .containsExactly(
                ValidationError("$.cards[0].question", ValidationCode.BLANK, "must not be blank"),
                ValidationError(
                    "$.cards[0].answer",
                    ValidationCode.INVALID_CHARACTERS,
                    "must not contain control or invisible formatting characters",
                ),
                ValidationError("$.cards[0].flags[0].severity", ValidationCode.NOT_ONE_OF, "must be one of \"info\", \"warning\""),
                ValidationError("$.cards[1].correct[1]", ValidationCode.INVALID_INDEX, "must be the index of an option"),
                ValidationError("$.cards[1].correct[2]", ValidationCode.DUPLICATE_INDEX, "duplicate index"),
                ValidationError("$.cards[1].provenance", ValidationCode.NOT_ONE_OF, "must be one of \"author\", \"ai\", \"user\""),
            ).inOrder()
    }

    @Test
    fun reportsInvalidFlagLinksWithPaths() {
        val doi = "\"https://doi.org/10.1016/j.resuscitation.2025.110752\""

        fun withLinks(links: String) = validJson.replace("[$doi]", links)

        assertThat(errorsOf(withLinks("[$doi, \"javascript:alert(1)\", \"https://u@evil.example/\"]")))
            .containsExactly(
                ValidationError("$.cards[0].flags[0].links[1]", ValidationCode.INVALID_LINK, "must be an absolute https URL with a host"),
                ValidationError("$.cards[0].flags[0].links[2]", ValidationCode.INVALID_LINK, "must not contain user information"),
            ).inOrder()
        assertThat(errorsOf(withLinks(List(CardLimits.MAX_FLAG_LINKS + 1) { doi }.joinToString(prefix = "[", postfix = "]"))))
            .containsExactly(
                ValidationError(
                    "$.cards[0].flags[0].links",
                    ValidationCode.TOO_MANY,
                    "must contain at most ${CardLimits.MAX_FLAG_LINKS} entries",
                ),
            )
        assertThat(
            errorsOf(withLinks(doi)),
        ).containsExactly(ValidationError("$.cards[0].flags[0].links", ValidationCode.WRONG_TYPE, "must be an array"))
        assertThat(
            errorsOf(withLinks("[42]")),
        ).containsExactly(ValidationError("$.cards[0].flags[0].links[0]", ValidationCode.WRONG_TYPE, "must be a string"))
    }

    @Test
    fun flagsWithoutLinksStayValid() {
        val json = validJson.replace(Regex(""",\s*"links": \[[^\]]*]"""), "")
        val result = format.decode(json) as DeckParseResult.Success
        assertThat(
            result.deck.cards[0]
                .contentFlags
                .single()
                .links,
        ).isEmpty()
    }

    @Test
    fun rejectsFieldsThatDoNotBelongToTheCardType() {
        assertThat(errorsOf(validJson.replace("\"answer\": \"4-5 cm\",", "\"answer\": \"4-5 cm\", \"options\": [\"a\", \"b\"],")))
            .containsExactly(ValidationError("$.cards[0].options", ValidationCode.NOT_ALLOWED_FOR_TYPE, "not allowed for this card type"))
        assertThat(errorsOf(validJson.replace("\"type\": \"mc\",", "\"type\": \"mc\", \"answer\": \"x\",")))
            .containsExactly(ValidationError("$.cards[1].answer", ValidationCode.NOT_ALLOWED_FOR_TYPE, "not allowed for this card type"))
    }

    @Test
    fun reportsMissingAndMistypedCardFields() {
        assertThat(errorsOf(validJson.replace("\"answer\": \"4-5 cm\",", "")))
            .containsExactly(ValidationError("$.cards[0].answer", ValidationCode.REQUIRED, "is required"))
        assertThat(errorsOf(validJson.replace("\"type\": \"mc\"", "\"type\": \"<essay>\"")))
            .containsExactly(ValidationError("$.cards[1].type", ValidationCode.NOT_ONE_OF, "must be one of \"qa\", \"mc\""))
        assertThat(errorsOf(validJson.replace("\"options\": [\"110\", \"112\"]", "\"options\": [\"110\"]")))
            .containsExactly(ValidationError("$.cards[1].options", ValidationCode.TOO_FEW, "must contain at least 2 entries"))
        assertThat(errorsOf(validJson.replace("\"correct\": [1]", "\"correct\": []")))
            .containsExactly(ValidationError("$.cards[1].correct", ValidationCode.TOO_FEW, "must not be empty"))
        assertThat(errorsOf(validJson.replace("\"tags\": [\"HLW\"]", "\"tags\": \"HLW\"")))
            .containsExactly(ValidationError("$.cards[0].tags", ValidationCode.WRONG_TYPE, "must be an array"))
        assertThat(errorsOf(validJson.replace("\"source\": \"Kapitel 4, S. 32\"", "\"source\": null")))
            .containsExactly(ValidationError("$.cards[0].source", ValidationCode.WRONG_TYPE, "must be a string"))
        assertThat(errorsOf(validJson.replace("\"provenance\": \"author\",", "")))
            .containsExactly(ValidationError("$.cards[0].provenance", ValidationCode.REQUIRED, "is required"))
        assertThat(errorsOf(validJson.replace("\"id\": \"san-a-001\"", "\"id\": \"../etc\"")))
            .containsExactly(ValidationError("$.cards[0].id", ValidationCode.INVALID_ID, "must match ${CardId.PATTERN.pattern}"))
        assertThat(errorsOf(validJson.replace("\"cards\": [", "\"cards\": [ 42,")))
            .containsExactly(ValidationError("$.cards[0]", ValidationCode.WRONG_TYPE, "must be an object"))
    }

    @Test
    fun rejectsDuplicateIdsAndDuplicateQuestionsOfCardsWithoutId() {
        val duplicateId = validJson.replace("\"type\": \"mc\"", "\"id\": \"san-a-001\", \"type\": \"mc\"")
        assertThat(errorsOf(duplicateId)).containsExactly(ValidationError("$.cards[1].id", ValidationCode.DUPLICATE_ID, "duplicate id"))

        val sameQuestion = """{ "type": "qa", "question": "notruf", "answer": "112", "provenance": "user" }"""
        val duplicateQuestion = validJson.replace("\"cards\": [", "\"cards\": [ $sameQuestion,")
        assertThat(errorsOf(duplicateQuestion))
            .containsExactly(
                ValidationError(
                    "$.cards[2].question",
                    ValidationCode.DUPLICATE_QUESTION,
                    "duplicate question (cards without id need distinct questions)",
                ),
            )
    }

    @Test
    fun reportsTooLongTextsAndLinksWithTheirCode() {
        val longQuestion = "GEHEIM".repeat(200)
        val longLink = "https://doi.org/" + "a".repeat(SourceLink.MAX_LENGTH)
        val json =
            validJson
                .replace("\"Wie tief wird gedrückt?\"", "\"$longQuestion\"")
                .replace("https://doi.org/10.1016/j.resuscitation.2025.110752", longLink)

        assertThat(errorsOf(json).map { it.path to it.code })
            .containsExactly(
                "$.cards[0].question" to ValidationCode.TOO_LONG,
                "$.cards[0].flags[0].links[0]" to ValidationCode.TOO_LONG,
            ).inOrder()
    }

    @Test
    fun tooManyCardsIsReportedWithoutCheckingEachCard() {
        val result = DeckFormat(DeckFormatLimits(maxCards = 1)).decode(validJson.replace("\"4-5 cm\"", "\"\""))
        assertThat(result).isEqualTo(failure("$.cards", ValidationCode.TOO_MANY, "must contain at most 1 entries"))
    }

    @Test
    fun enforcesCountLimitsPerCard() {
        val tags = List(CardLimits.MAX_TAGS + 1) { "\"t$it\"" }.joinToString()
        assertThat(errorsOf(validJson.replace("\"tags\": [\"HLW\"]", "\"tags\": [$tags]")))
            .containsExactly(
                ValidationError("$.cards[0].tags", ValidationCode.TOO_MANY, "must contain at most ${CardLimits.MAX_TAGS} entries"),
            )
    }

    @Test
    fun errorMessagesNeverEchoLargeOrUnsafeInput() {
        val hugeKey = "k".repeat(1_000_000)
        val errors = errorsOf(validJson.replace("\"provenance\": \"user\"", "\"provenance\": \"user\", \"$hugeKey‮\": 1"))
        assertThat(errors.single().path).isEqualTo("$.cards[1]")
        assertThat(errors.single().message).isEqualTo("unknown field \"${"k".repeat(40)}…\"")

        val unsafe = errorsOf(validJson.replace("\"provenance\": \"user\"", "\"provenance\": \"user\", \"<b>\\n\": 1")).single()
        assertThat(unsafe.message).isEqualTo("unknown field \"\\u003cb\\u003e\\u000a\"")
    }

    @Test
    fun capsNumberOfReportedErrors() {
        val cards = List(150) { """{ "type": "qa", "question": " ", "answer": "a", "provenance": "user" }""" }.joinToString(",")
        val json = """{ "formatVersion": 1, "deck": { "id": "d", "title": "t", "version": 1 }, "cards": [$cards] }"""
        assertThat(errorsOf(json)).hasSize(DeckFormatLimits().maxErrors)
    }

    @Test
    fun deeplyNestedInputFailsGracefully() {
        val depth = 100_000
        val nested = "[".repeat(depth) + "]".repeat(depth)
        assertThat(errorsOf(nested)).isNotEmpty()
        assertThat(errorsOf(validJson.replace("\"version\": 3", "\"version\": 3, \"x\": $nested"))).isNotEmpty()
    }

    @Test
    fun rejectsDeepNestingBeforeParsing() {
        val nested = "[".repeat(4 * 1024 * 1024 - 2) + "]]"
        assertThat(errorsOf(nested)).containsExactly(ValidationError("$", ValidationCode.NOT_JSON, "is nested too deeply"))
        val seventeen = "[".repeat(17) + "]".repeat(17)
        assertThat(errorsOf(seventeen)).containsExactly(ValidationError("$", ValidationCode.NOT_JSON, "is nested too deeply"))
        // Brackets inside strings do not count.
        val quoted = validJson.replace("\"version\": 3", "\"version\": 3, \"x\": \"${"[".repeat(100)}\\\"[\"")
        assertThat(errorsOf(quoted).map { it.code }).containsExactly(ValidationCode.UNKNOWN_FIELD)
    }

    @Test
    fun readsTheOptionalPassPercentAndRoundTripsIt() {
        val json = validJson.replace("\"version\": 3", "\"version\": 3, \"passPercent\": 70")
        val deck = (format.decode(json) as DeckParseResult.Success).deck

        assertThat(deck.passPercent).isEqualTo(70)
        assertThat(encoded(stored(deck))).contains("\"passPercent\": 70")
        assertThat(format.decode(encoded(stored(deck)))).isEqualTo(DeckParseResult.Success(deck))
    }

    @Test
    fun aMissingPassPercentIsNotWritten() {
        assertThat((format.decode(validJson) as DeckParseResult.Success).deck.passPercent).isNull()
        assertThat(encoded(stored(expectedDeck))).doesNotContain("passPercent")
    }

    @Test
    fun acceptsPassPercentsFromOneToHundred() {
        listOf(1, 100).forEach { percent ->
            val json = validJson.replace("\"version\": 3", "\"version\": 3, \"passPercent\": $percent")
            assertThat((format.decode(json) as DeckParseResult.Success).deck.passPercent).isEqualTo(percent)
        }
    }

    @Test
    fun rejectsPassPercentsOutsideOneToHundred() {
        listOf("0", "101", "-5").forEach { percent ->
            assertThat(errorsOf(validJson.replace("\"version\": 3", "\"version\": 3, \"passPercent\": $percent")))
                .containsExactly(ValidationError("$.deck.passPercent", ValidationCode.NOT_ONE_OF, "must be between 1 and 100"))
        }
    }

    @Test
    fun aPassPercentMustBeAnInteger() {
        listOf("70.5", "\"70\"", "true", "null").forEach { percent ->
            assertThat(errorsOf(validJson.replace("\"version\": 3", "\"version\": 3, \"passPercent\": $percent")))
                .containsExactly(ValidationError("$.deck.passPercent", ValidationCode.WRONG_TYPE, "must be an integer"))
        }
    }

    @Test
    fun rejectsMoreValuesThanTheCardLimitAllowsBeforeParsing() {
        val values = "[" + "0,".repeat(2_000_000) + "0]"
        assertThat(errorsOf(values)).containsExactly(ValidationError("$", ValidationCode.TOO_LARGE, "has too many values"))
        val small = DeckFormat(DeckFormatLimits(maxCards = 1))
        assertThat(small.decode("[" + "0,".repeat(300) + "0]")).isEqualTo(failure("$", ValidationCode.TOO_LARGE, "has too many values"))
    }

    private fun stored(
        deck: ImportedDeck,
        extra: List<Card> = emptyList(),
    ) = Deck(deck.id, deck.title, deck.description, deck.version, Deck.Origin.USER, deck.cards + extra, deck.category, deck.passPercent)

    private fun encoded(deck: Deck): String {
        val result = format.encode(deck)
        assertThat(result).isInstanceOf(DeckEncodeResult.Success::class.java)
        return (result as DeckEncodeResult.Success).json
    }

    private fun failure(
        path: String,
        code: ValidationCode,
        message: String,
    ) = DeckParseResult.Failure(listOf(ValidationError(path, code, message)))

    private fun errorsOf(json: String): List<ValidationError> {
        val result = format.decode(json)
        assertThat(result).isInstanceOf(DeckParseResult.Failure::class.java)
        return (result as DeckParseResult.Failure).errors
    }
}
