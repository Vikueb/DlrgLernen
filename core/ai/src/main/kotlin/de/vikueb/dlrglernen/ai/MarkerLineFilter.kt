package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.DeviationMarker

/**
 * Removes lines starting with `:::` (the [DeviationMarker]s, also indented) from a streamed answer, so the chat shows no guideline
 * block for it: the on-device model is not asked for one and its own would be unfounded. Text passes on at once,
 * except the start of a line while it may still become a marker.
 */
internal class MarkerLineFilter {
    private val line = StringBuilder()
    private var dropping = false
    private var passing = false

    /** The part of [piece] that can be shown now. */
    fun accept(piece: String): String =
        buildString {
            piece.forEach { char ->
                when {
                    passing -> append(char)
                    dropping -> Unit
                    else -> decide(char)
                }
                if (char == '\n') startLine()
            }
        }

    /** What is still held back once the answer has ended: a started line that is no marker. */
    fun finish(): String = if (dropping) "" else line.toString().also { line.clear() }

    private fun StringBuilder.decide(char: Char) {
        line.append(char)
        when {
            line.trimStart().startsWith(MARKER) -> {
                dropping = true
                line.clear()
            }

            !MARKER.startsWith(line.trimStart()) -> {
                passing = true
                append(line)
                line.clear()
            }
        }
    }

    private fun startLine() {
        line.clear()
        dropping = false
        passing = false
    }

    private companion object {
        val MARKER = DeviationMarker.CLOSE
    }
}
