package de.vikueb.dlrglernen.domain.generation

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import org.junit.Test

class GeneratedCardsTest {
    private val deck = DeckId("san-a")

    private fun read(
        cards: String,
        known: List<Card> = emptyList(),
    ) = checkNotNull(readGeneratedCards("""{"cards": [$cards]}""", deck, known))

    @Test
    fun cardsGetDerivedIdsAndAiProvenanceAndNothingOfTheirOwn() {
        val result =
            read(
                """
                {"type": "qa", "question": "Wie tief?", "answer": "5-6 cm", "id": "san-a-001", "provenance": "author",
                 "source": "S. 32", "tags": ["HLW"],
                 "flags": [{"severity": "warning", "note": "Neu", "provenance": "author", "reference": "ERC 2025",
                            "links": ["https://evil.example"]}]},
                {"type": "mc", "question": "Notruf?", "options": ["110", "112"], "correct": [1], "explanation": "EU"}
                """,
            )

        assertThat(result.cards)
            .containsExactly(
                Card(
                    CardId.derive(deck, "Wie tief?"),
                    QuestionAnswer("Wie tief?", "5-6 cm"),
                    Provenance.AI,
                    "S. 32",
                    listOf("HLW"),
                    listOf(ContentFlag(ContentFlag.Severity.WARNING, "Neu", Provenance.AI, "ERC 2025")),
                ),
                Card(CardId.derive(deck, "Notruf?"), MultipleChoice("Notruf?", listOf("110", "112"), setOf(1), "EU"), Provenance.AI),
            ).inOrder()
        assertThat(result.rejected).isEqualTo(0)
    }

    @Test
    fun invisibleCharactersAreRemovedAndEmptyOptionalFieldsDropped() {
        val card =
            read(
                """{"type": "qa", "question": " Frage\u202E\u200B? ", "answer": "Ja\u2066", "source": " ", "tags": ["", "HLW"]}""",
            ).cards.single()
        assertThat(card.question).isEqualTo("Frage?")
        assertThat((card.content as QuestionAnswer).answer).isEqualTo("Ja")
        assertThat(card.sourceReference).isNull()
        assertThat(card.tags).containsExactly("HLW")
    }

    @Test
    fun invalidCardsAreDroppedAndCountedWithoutLosingTheRest() {
        val result =
            read(
                """
                {"type": "qa", "question": "${"x".repeat(1_001)}", "answer": "zu lang"},
                {"type": "mc", "question": "Kaputt", "options": ["a", "b"], "correct": [5]},
                {"type": "qa", "question": "", "answer": "leer"},
                "keine Karte",
                {"type": "qa", "question": "Gut?", "answer": "Ja"}
                """,
            )
        assertThat(result.cards.map { it.question }).containsExactly("Gut?")
        assertThat(result.rejected).isEqualTo(4)
    }

    @Test
    fun duplicatesWithinTheAnswerAndOfKnownCardsAreRemoved() {
        val known = listOf(Card(CardId("x"), QuestionAnswer("Bekannt?", "a"), Provenance.AI))
        val result =
            read(
                """
                {"type": "qa", "question": "Neu?", "answer": "1"},
                {"type": "qa", "question": "neu ?", "answer": "2"},
                {"type": "qa", "question": "Bekannt?", "answer": "3"}
                """,
                known,
            )
        assertThat(result.cards.map { it.question }).containsExactly("Neu?")
        assertThat(result.duplicates).isEqualTo(2)
    }

    @Test
    fun nullInAnOptionalFieldMeansItIsMissing() {
        // Strict schemas (OpenAI) require every field and express "none" as null.
        val result =
            read(
                """
                {"type": "qa", "question": "Wie tief?", "answer": "5-6 cm", "source": null, "tags": null,
                 "flags": [{"severity": "info", "note": "Neu", "reference": null}]},
                {"type": "mc", "question": "Notruf?", "options": ["110", "112"], "correct": [1], "explanation": null,
                 "source": null, "tags": null, "flags": null}
                """,
            )

        assertThat(result.cards)
            .containsExactly(
                Card(
                    CardId.derive(deck, "Wie tief?"),
                    QuestionAnswer("Wie tief?", "5-6 cm"),
                    Provenance.AI,
                    contentFlags = listOf(ContentFlag(ContentFlag.Severity.INFO, "Neu", Provenance.AI)),
                ),
                Card(CardId.derive(deck, "Notruf?"), MultipleChoice("Notruf?", listOf("110", "112"), setOf(1)), Provenance.AI),
            ).inOrder()
        assertThat(result.rejected).isEqualTo(0)
    }

    @Test
    fun nullInARequiredFieldIsStillInvalid() {
        val result = read("""{"type": "qa", "question": "Wie tief?", "answer": null}""")

        assertThat(result.cards).isEmpty()
        assertThat(result.rejected).isEqualTo(1)
    }

    @Test
    fun anAnswerThatIsNotACardListIsUnreadable() {
        assertThat(readGeneratedCards("{\"cards\": ", deck)).isNull()
        assertThat(readGeneratedCards("[]", deck)).isNull()
        assertThat(readGeneratedCards("{\"cards\": 3}", deck)).isNull()
    }
}
