package de.vikueb.dlrglernen.domain.ai

import com.google.common.truth.Truth.assertThat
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
}
