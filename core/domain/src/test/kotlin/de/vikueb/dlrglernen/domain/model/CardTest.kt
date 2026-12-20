package de.vikueb.dlrglernen.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class CardTest {
    @Test
    fun questionAnswerRequiresValidQuestionAndAnswer() {
        assertInvalid { QuestionAnswer(" ", "answer") }
        assertInvalid { QuestionAnswer("question", "") }
        assertInvalid { QuestionAnswer("q".repeat(TextField.QUESTION.maxLength + 1), "answer") }
    }

    @Test
    fun multipleChoiceRequiresTwoToMaxValidOptions() {
        assertInvalid { MultipleChoice("q", listOf("a"), setOf(0)) }
        assertInvalid { MultipleChoice("q", listOf("a", " "), setOf(0)) }
        assertInvalid { MultipleChoice("q", List(CardLimits.MAX_OPTIONS + 1) { "o$it" }, setOf(0)) }
    }

    @Test
    fun multipleChoiceRequiresValidCorrectIndices() {
        assertInvalid { MultipleChoice("q", listOf("a", "b"), emptySet()) }
        assertInvalid { MultipleChoice("q", listOf("a", "b"), setOf(2)) }
        assertInvalid { MultipleChoice("q", listOf("a", "b"), setOf(-1)) }
    }

    @Test
    fun multipleChoiceRejectsBlankQuestionAndBlankExplanation() {
        assertInvalid { MultipleChoice("", listOf("a", "b"), setOf(0)) }
        assertInvalid { MultipleChoice("q", listOf("a", "b"), setOf(0), " ") }
    }

    @Test
    fun validMultipleChoiceExposesQuestion() {
        assertThat(MultipleChoice("Welche Farbe?", listOf("rot", "blau"), setOf(1), "Weil.").question).isEqualTo("Welche Farbe?")
    }

    @Test
    fun idsMustMatchTheSafeIdPattern() {
        assertInvalid { CardId(" ") }
        assertInvalid { CardId("a/b") }
        assertInvalid { CardId("x".repeat(101)) }
        assertThat(CardId("San-A_1.2").value).isEqualTo("San-A_1.2")
        assertInvalid { DeckId("") }
        assertInvalid { DeckId("x".repeat(65)) }
    }

    @Test
    fun derivedIdsAreDeterministicPerNormalizedQuestionAndValid() {
        val deck = DeckId("d".repeat(64))
        val id = CardId.derive(deck, "Was ist ein AED?")
        assertThat(id).isEqualTo(CardId.derive(deck, "  was ist ein  AED "))
        assertThat(id).isNotEqualTo(CardId.derive(deck, "Was ist CPR?"))
        assertThat(id.value).startsWith("${deck.value}.q-")
    }

    @Test
    fun cardRejectsInvalidTagsSourceReferenceAndTooManyEntries() {
        assertInvalid { card(tags = listOf("ok", " ")) }
        assertInvalid { card(tags = List(CardLimits.MAX_TAGS + 1) { "t$it" }) }
        assertInvalid { card(sourceReference = "") }
        assertInvalid { card(contentFlags = List(CardLimits.MAX_FLAGS + 1) { flag() }) }
    }

    @Test
    fun cardExposesQuestionOfItsContent() {
        assertThat(card().question).isEqualTo("Was ist ein AED?")
    }

    @Test
    fun contentFlagRequiresValidNoteAndReference() {
        assertInvalid { ContentFlag(ContentFlag.Severity.INFO, " ", Provenance.AI) }
        assertInvalid { ContentFlag(ContentFlag.Severity.WARNING, "note", Provenance.AI, "") }
    }

    @Test
    fun contentFlagCarriesAtMostThreeLinks() {
        val link = SourceLink("https://doi.org/10.1016/j.resuscitation.2025.110752")
        val flag = ContentFlag(ContentFlag.Severity.INFO, "note", Provenance.AUTHOR, "ERC 2025", List(CardLimits.MAX_FLAG_LINKS) { link })
        assertThat(flag.links).hasSize(CardLimits.MAX_FLAG_LINKS)
        assertThat(flag().links).isEmpty()
        assertInvalid {
            ContentFlag(
                ContentFlag.Severity.INFO,
                "note",
                Provenance.AUTHOR,
                links = List(CardLimits.MAX_FLAG_LINKS + 1) { link },
            )
        }
    }

    @Test
    fun cardCanCarryContentFlagsWithoutChangingItsContent() {
        val flagged = card(contentFlags = listOf(flag()))
        assertThat(flagged.contentFlags).containsExactly(flag())
        assertThat(flagged.content).isEqualTo(card().content)
    }

    private fun flag() = ContentFlag(ContentFlag.Severity.WARNING, "Kompressionstiefe geändert", Provenance.AI, "ERC-Leitlinien 2025")

    private fun card(
        tags: List<String> = emptyList(),
        sourceReference: String? = null,
        contentFlags: List<ContentFlag> = emptyList(),
    ) = Card(
        id = CardId("c1"),
        content = QuestionAnswer("Was ist ein AED?", "Ein automatisierter externer Defibrillator."),
        provenance = Provenance.AUTHOR,
        sourceReference = sourceReference,
        tags = tags,
        contentFlags = contentFlags,
    )

    private fun assertInvalid(block: () -> Unit) {
        assertThrows(IllegalArgumentException::class.java, block)
    }
}
