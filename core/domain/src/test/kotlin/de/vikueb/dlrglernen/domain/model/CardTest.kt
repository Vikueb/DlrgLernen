package de.vikueb.dlrglernen.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class CardTest {
    @Test
    fun questionAnswerRequiresNonBlankQuestionAndAnswer() {
        assertThrows(IllegalArgumentException::class.java) { QuestionAnswer(" ", "answer") }
        assertThrows(IllegalArgumentException::class.java) { QuestionAnswer("question", "") }
    }

    @Test
    fun multipleChoiceRequiresAtLeastTwoNonBlankOptions() {
        assertThrows(IllegalArgumentException::class.java) { MultipleChoice("q", listOf("a"), setOf(0)) }
        assertThrows(IllegalArgumentException::class.java) { MultipleChoice("q", listOf("a", " "), setOf(0)) }
    }

    @Test
    fun multipleChoiceRequiresValidCorrectIndices() {
        assertThrows(IllegalArgumentException::class.java) { MultipleChoice("q", listOf("a", "b"), emptySet()) }
        assertThrows(IllegalArgumentException::class.java) { MultipleChoice("q", listOf("a", "b"), setOf(2)) }
        assertThrows(IllegalArgumentException::class.java) { MultipleChoice("q", listOf("a", "b"), setOf(-1)) }
    }

    @Test
    fun multipleChoiceRejectsBlankQuestionAndBlankExplanation() {
        assertThrows(IllegalArgumentException::class.java) { MultipleChoice("", listOf("a", "b"), setOf(0)) }
        assertThrows(IllegalArgumentException::class.java) { MultipleChoice("q", listOf("a", "b"), setOf(0), " ") }
    }

    @Test
    fun validMultipleChoiceExposesQuestion() {
        val content = MultipleChoice("Welche Farbe?", listOf("rot", "blau"), setOf(1), "Weil.")
        assertThat(content.question).isEqualTo("Welche Farbe?")
    }

    @Test
    fun cardIdAndDeckIdMustNotBeBlank() {
        assertThrows(IllegalArgumentException::class.java) { CardId(" ") }
        assertThrows(IllegalArgumentException::class.java) { DeckId("") }
    }

    @Test
    fun cardRejectsBlankTagsAndSourceReference() {
        assertThrows(IllegalArgumentException::class.java) { card(tags = listOf("ok", " ")) }
        assertThrows(IllegalArgumentException::class.java) { card(sourceReference = "") }
    }

    @Test
    fun cardExposesQuestionOfItsContent() {
        assertThat(card().question).isEqualTo("Was ist ein AED?")
    }

    @Test
    fun contentFlagRequiresNonBlankNoteAndReference() {
        assertThrows(IllegalArgumentException::class.java) { ContentFlag(ContentFlag.Severity.INFO, " ") }
        assertThrows(IllegalArgumentException::class.java) { ContentFlag(ContentFlag.Severity.WARNING, "note", "") }
    }

    @Test
    fun cardCanCarryContentFlagsWithoutChangingItsContent() {
        val flag = ContentFlag(ContentFlag.Severity.WARNING, "Kompressionstiefe geändert", "ERC-Leitlinien 2025")
        val flagged = card(contentFlags = listOf(flag))
        assertThat(flagged.contentFlags).containsExactly(flag)
        assertThat(flagged.content).isEqualTo(card().content)
    }

    private fun card(
        tags: List<String> = emptyList(),
        sourceReference: String? = null,
        contentFlags: List<ContentFlag> = emptyList(),
    ) = Card(
        id = CardId("c1"),
        deckId = DeckId("d1"),
        content = QuestionAnswer("Was ist ein AED?", "Ein automatisierter externer Defibrillator."),
        sourceReference = sourceReference,
        tags = tags,
        contentFlags = contentFlags,
    )
}
