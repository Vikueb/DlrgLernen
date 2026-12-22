package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.ai.UntrustedText

/**
 * The text of a streamed chat answer, shared by all providers. Model output is untrusted: invisible characters are
 * removed and the answer is cut at [ChatLimits.MAX_ANSWER_CHARS].
 */
internal class AnswerText {
    private val text = StringBuilder()

    /** Whether the answer reached its length limit; it then ends as truncated without reading further. */
    var full = false
        private set

    val value: String get() = text.toString()

    val isBlank: Boolean get() = text.isBlank()

    /** Appends [raw] as far as the limit allows: the cleaned part as a delta, or null if nothing visible was added. */
    fun append(raw: String): AiEvent.Delta? {
        val clean = UntrustedText.sanitize(raw)
        val part = UntrustedText.sanitize(clean, ChatLimits.MAX_ANSWER_CHARS - text.length)
        full = part.length < clean.length || text.length + part.length >= ChatLimits.MAX_ANSWER_CHARS
        if (part.isEmpty()) return null
        text.append(part)
        return AiEvent.Delta(part)
    }
}
