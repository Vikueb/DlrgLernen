package de.vikueb.dlrglernen.domain.ai

import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role

/** Size limits of the card chat. */
object ChatLimits {
    /** Characters of a question; the input field stops there, longer text is cut before sending. */
    const val MAX_QUESTION_CHARS = 1_000

    /** Stored messages per card; older ones are removed. Even, so whole question/answer pairs are kept. */
    const val MAX_STORED_MESSAGES = 200

    /** Messages of the history sent with a question. */
    const val MAX_PROMPT_MESSAGES = 20

    /** Characters of the history sent with a question, bounding the cost of long answers. */
    const val MAX_PROMPT_CHARS = 30_000

    /** Characters of an answer that are shown and stored. */
    const val MAX_ANSWER_CHARS = 20_000
}

/**
 * The part of [history] (oldest first) to send with a new question: the newest complete question/answer pairs
 * within [maxMessages] and [maxChars]. Unanswered questions, answers without a question and pairs with blank text
 * (the API rejects empty text blocks) are left out, so the result alternates between user and assistant and starts
 * with a question.
 */
fun promptHistory(
    history: List<ChatMessage>,
    maxMessages: Int = ChatLimits.MAX_PROMPT_MESSAGES,
    maxChars: Int = ChatLimits.MAX_PROMPT_CHARS,
): List<ChatMessage> {
    val pairs =
        history
            .zipWithNext()
            .filter { (question, answer) -> question.role == Role.USER && answer.role == Role.ASSISTANT }
            .filterNot { (question, answer) -> UntrustedText.isBlank(question.text) || UntrustedText.isBlank(answer.text) }
    var messages = 0
    var chars = 0
    return pairs
        .asReversed()
        .takeWhile { (question, answer) ->
            messages += 2
            chars += question.text.length + answer.text.length
            messages <= maxMessages && chars <= maxChars
        }.asReversed()
        .flatMap { it.toList() }
}
