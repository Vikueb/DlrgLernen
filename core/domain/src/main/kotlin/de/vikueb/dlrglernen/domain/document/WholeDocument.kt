package de.vikueb.dlrglernen.domain.document

import de.vikueb.dlrglernen.domain.generation.PROMPT_TOKENS
import de.vikueb.dlrglernen.domain.generation.TokenEstimate

/**
 * Asking with the whole document ("Ganze Unterlage fragen"): whether it fits one request and what a question costs
 * in tokens. Both providers' chat models take about a million tokens (Anthropic 1 M, Gemini 1 048 576, input and
 * output together); the document gets what is left after the answer, the chat history and the prompt.
 */
object WholeDocument {
    private const val CONTEXT_TOKENS = 1_000_000L
    private const val OUTPUT_TOKENS = 8_192L
    private const val HISTORY_TOKENS = 10_000L
    private const val CHARS_PER_TOKEN = 3L

    /** The largest document that is sent whole. */
    const val MAX_TOKENS = CONTEXT_TOKENS - OUTPUT_TOKENS - HISTORY_TOKENS - PROMPT_TOKENS

    /** A typical answer and a typical new question with its history (rough). */
    const val ANSWER_TOKENS = 1_000L
    const val QUESTION_TOKENS = 1_000L

    /** The citation of an answer that had the whole document. */
    const val CITATION = "ganze Unterlage"

    /** What an answer with the whole [passages] records: each document once. */
    fun refs(passages: List<SourcePassage>): List<PassageRef> =
        passages.distinctBy { it.documentId }.map { PassageRef(it.id, CITATION, it.documentName) }

    /** Rough tokens of [chars] characters (German text, about 3 characters a token). */
    fun tokens(chars: Long): Long = (chars + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN

    fun fits(chars: Long): Boolean = tokens(chars) <= MAX_TOKENS

    /**
     * The tokens of one question with a document of [chars] characters. With a prompt cache ([cached], Anthropic)
     * the first question writes document and prompt to it and each [followUp] reads them; without, every question
     * sends them again.
     */
    fun estimate(
        chars: Long,
        cached: Boolean,
        followUp: Boolean,
    ): TokenEstimate {
        val prefix = tokens(chars) + PROMPT_TOKENS
        return when {
            !cached -> TokenEstimate(1, prefix + QUESTION_TOKENS, 0, 0, ANSWER_TOKENS, prefix + QUESTION_TOKENS)
            followUp -> TokenEstimate(1, QUESTION_TOKENS, 0, prefix, ANSWER_TOKENS, prefix + QUESTION_TOKENS)
            else -> TokenEstimate(1, 0, prefix, 0, ANSWER_TOKENS, prefix)
        }
    }
}
