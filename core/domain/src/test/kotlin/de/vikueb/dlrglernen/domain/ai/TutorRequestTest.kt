package de.vikueb.dlrglernen.domain.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.document.MAX_PASSAGE_CHARS
import de.vikueb.dlrglernen.domain.document.SourcePassage
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import org.junit.Test

class TutorRequestTest {
    private val card = Card(CardId("c"), QuestionAnswer("F?", "A"), Provenance.AUTHOR)

    private fun request(question: String) =
        TutorRequest(
            card,
            "San A",
            emptyList(),
            question,
            AiSelection(AiProvider.GEMINI, AiModelChoice.FAST),
        )

    @Test
    fun rejectsABlankOrInvisibleQuestion() {
        listOf("", "  \n", "\u200B\u202E").forEach {
            assertThat(runCatching { request(it) }.exceptionOrNull()).isInstanceOf(IllegalArgumentException::class.java)
        }
        assertThat(request(" Warum? ").question).isEqualTo(" Warum? ")
    }

    @Test
    fun selectedPassagesStayWithinTheBudget() {
        val passage = SourcePassage(1, 1, "San A", 0, 0, "1", "a".repeat(MAX_PASSAGE_CHARS))
        assertThat(request("Warum?").copy(passages = List(5) { passage }).passages).hasSize(5)

        listOf(
            List(6) { passage.copy(text = "kurz") },
            listOf(passage.copy(text = "a".repeat(MAX_PASSAGE_CHARS + 1))),
            List(5) { passage } + passage.copy(text = "a"),
            listOf(passage.copy(text = " \u200B")),
        ).forEach { passages ->
            assertThat(runCatching { request("Warum?").copy(passages = passages) }.exceptionOrNull())
                .isInstanceOf(IllegalArgumentException::class.java)
        }
    }

    @Test
    fun aWholeDocumentMayBeLongButNotEmpty() {
        val pages = List(20) { SourcePassage(it.toLong(), 1, "San A", it, it, null, "a".repeat(MAX_PASSAGE_CHARS)) }
        assertThat(request("Warum?").copy(passages = pages, wholeDocument = true).passages).hasSize(20)

        assertThat(runCatching { request("Warum?").copy(wholeDocument = true) }.exceptionOrNull())
            .isInstanceOf(IllegalArgumentException::class.java)
    }
}
