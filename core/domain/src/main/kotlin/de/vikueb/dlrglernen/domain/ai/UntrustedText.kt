package de.vikueb.dlrglernen.domain.ai

/**
 * Cleaning of text that crosses the AI boundary in either direction: deck content and questions sent to the model,
 * and model output shown to the user. Control characters (except line breaks and tabs) and invisible format
 * characters (Unicode category Cf: bidi controls, zero-width and tag characters, which can hide instructions or
 * reorder what is displayed) are removed.
 */
object UntrustedText {
    private val invisible = Regex("[\\p{Cc}&&[^\\n\\t]]|\\p{Cf}")

    /** [text] without invisible characters, cut to [maxChars] without splitting a surrogate pair. */
    fun sanitize(
        text: String,
        maxChars: Int = Int.MAX_VALUE,
    ): String {
        val clean = text.replace(invisible, "")
        if (clean.length <= maxChars) return clean
        val cut = clean.take(maxChars)
        return if (cut.last().isHighSurrogate()) cut.dropLast(1) else cut
    }

    /** Whether [text] shows nothing once sanitized. */
    fun isBlank(text: String): Boolean = sanitize(text).isBlank()
}
