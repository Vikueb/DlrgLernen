package de.vikueb.dlrglernen.domain.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
import org.junit.Test
import java.time.Instant

class PromptHistoryTest {
    private fun user(text: String) = ChatMessage(Role.USER, text, Instant.EPOCH)

    private fun ai(text: String) = ChatMessage(Role.ASSISTANT, text, Instant.EPOCH)

    @Test
    fun keepsAnsweredExchangesInOrder() {
        val history = listOf(user("q1"), ai("a1"), user("q2"), ai("a2"))

        assertThat(promptHistory(history)).containsExactlyElementsIn(history).inOrder()
    }

    @Test
    fun dropsQuestionsWithoutAnswerAndAnswersWithoutQuestion() {
        val history = listOf(ai("orphan"), user("q1"), user("q2"), ai("a2"), user("unanswered"))

        assertThat(promptHistory(history)).containsExactly(user("q2"), ai("a2")).inOrder()
    }

    @Test
    fun keepsOnlyTheNewestMessagesUpToTheCount() {
        val history = (1..30).flatMap { listOf(user("q$it"), ai("a$it")) }

        val kept = promptHistory(history)

        assertThat(kept).hasSize(ChatLimits.MAX_PROMPT_MESSAGES)
        assertThat(kept.first()).isEqualTo(user("q21"))
        assertThat(kept.last()).isEqualTo(ai("a30"))
    }

    @Test
    fun keepsWholeExchangesWithinTheCharacterBudget() {
        val history = listOf(user("q1"), ai("a".repeat(50)), user("q2"), ai("b".repeat(40)))

        assertThat(promptHistory(history, maxChars = 50)).containsExactly(user("q2"), ai("b".repeat(40))).inOrder()
        assertThat(promptHistory(history, maxChars = 41)).isEmpty()
    }

    @Test
    fun anOddMessageLimitStillKeepsWholeExchanges() {
        val history = listOf(user("q1"), ai("a1"), user("q2"), ai("a2"))

        assertThat(promptHistory(history, maxMessages = 3)).containsExactly(user("q2"), ai("a2")).inOrder()
    }

    @Test
    fun skipsPairsWithBlankOrInvisibleText() {
        val history = listOf(user("q1"), ai(" \u200B\n"), user("\u202E"), ai("a"), user("q2"), ai("a2"))

        assertThat(promptHistory(history)).containsExactly(user("q2"), ai("a2")).inOrder()
    }
}
