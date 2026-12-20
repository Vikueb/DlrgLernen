package de.vikueb.dlrglernen.domain.ai

/**
 * Markers the system prompt asks the model to put around deviations of the card from current guidelines, each on a
 * line of its own: `:::abweichung`, the deviation, `:::`.
 */
object DeviationMarker {
    const val OPEN = ":::abweichung"
    const val CLOSE = ":::"
}

/** A part of an AI answer. */
sealed interface AnswerSegment {
    val text: String

    data class Text(
        override val text: String,
    ) : AnswerSegment

    /** A possible deviation of the card from current guidelines, to be highlighted. */
    data class Deviation(
        override val text: String,
    ) : AnswerSegment
}

/**
 * Splits [answer] into text and [DeviationMarker] blocks. A marker counts only as a whole line (surrounding spaces
 * allowed); blocks do not nest; an unclosed block (e.g. while streaming) runs to the end. Blank segments are dropped,
 * blank lines around a segment trimmed.
 */
fun splitGuidelineDeviations(answer: String): List<AnswerSegment> {
    val segments = mutableListOf<AnswerSegment>()
    val lines = mutableListOf<String>()
    var inDeviation = false

    fun flush() {
        val text = lines.dropWhile(String::isBlank).dropLastWhile(String::isBlank).joinToString("\n")
        if (text.isNotEmpty()) segments += if (inDeviation) AnswerSegment.Deviation(text) else AnswerSegment.Text(text)
        lines.clear()
    }

    answer.lines().forEach { line ->
        val marker = line.trim()
        when {
            !inDeviation && marker == DeviationMarker.OPEN -> flush().also { inDeviation = true }
            inDeviation && marker == DeviationMarker.CLOSE -> flush().also { inDeviation = false }
            else -> lines += line
        }
    }
    flush()
    return segments
}
