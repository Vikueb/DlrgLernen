package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.DeviationMarker
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
import org.junit.Test
import java.time.Instant

class OnDevicePromptTest {
    @Test
    fun theCardGoesWithTheFirstQuestionAndTheSystemPromptIsShort() {
        val conversation = OnDevicePrompt.conversation(request(question = "Warum 30?"))

        assertThat(conversation.history).isEmpty()
        assertThat(conversation.question).startsWith("<karte>")
        assertThat(conversation.question).endsWith("Warum 30?")
        assertThat(conversation.system).doesNotContain(DeviationMarker.OPEN)
        assertThat(conversation.system).contains("<hinweise>")
        assertThat(conversation.system).contains("112")
        assertThat(conversation.system.length).isLessThan(TutorPrompt.SYSTEM.length / 2)
    }

    @Test
    fun passagesGoRightBeforeTheQuestion() {
        val conversation = OnDevicePrompt.conversation(request(passages = listOf(sourcePassage("Druckpunkt Brustmitte"))))

        assertThat(conversation.question).contains("<stelle seite=\"S. 32\">Druckpunkt Brustmitte</stelle>")
        assertThat(conversation.question.indexOf("<unterlage")).isLessThan(conversation.question.indexOf("Warum?"))
    }

    @Test
    fun historyKeepsTheCardInTheFirstMessage() {
        val conversation = OnDevicePrompt.conversation(request(history = pairs(1)))

        assertThat(conversation.history.map { it.role }).containsExactly(Role.USER, Role.ASSISTANT).inOrder()
        assertThat(
            conversation.history
                .first()
                .blocks
                .first(),
        ).startsWith("<karte>")
        assertThat(conversation.question).isEqualTo("Warum?")
    }

    @Test
    fun theOldestPairsGoWhenTheInputWouldGrowTooLong() {
        val long = "x".repeat(1_500)
        val conversation = OnDevicePrompt.conversation(request(history = pairs(10, long)))

        val chars =
            conversation.system.length + conversation.history.sumOf { turn -> turn.blocks.sumOf { it.length } } +
                conversation.question.length
        assertThat(chars).isAtMost(OnDevicePrompt.MAX_INPUT_CHARS)
        assertThat(conversation.history).isNotEmpty()
        assertThat(
            conversation.history
                .last()
                .blocks
                .last(),
        ).isEqualTo("Antwort 9 $long")
    }

    private fun pairs(
        count: Int,
        filler: String = "",
    ) = (0 until count).flatMap {
        listOf(
            ChatMessage(Role.USER, "Frage $it $filler".trim(), Instant.EPOCH),
            ChatMessage(Role.ASSISTANT, "Antwort $it $filler".trim(), Instant.EPOCH),
        )
    }
}
