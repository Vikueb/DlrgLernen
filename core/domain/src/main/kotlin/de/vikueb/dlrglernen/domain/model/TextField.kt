package de.vikueb.dlrglernen.domain.model

/**
 * Rules for every user-visible text, shared by the domain model, the deck file reader and (later) the UI.
 * Lengths count UTF-16 code units (Kotlin `String.length`). Line breaks and tabs are allowed; other control
 * characters (Unicode category Cc), bidi marks and embedding/override/isolate characters, and the Unicode line and
 * paragraph separators are not.
 */
enum class TextField(
    val maxLength: Int,
    private val allowBlank: Boolean = false,
) {
    TITLE(200),
    DESCRIPTION(4_000, allowBlank = true),
    QUESTION(1_000),
    ANSWER(4_000),
    OPTION(300),
    EXPLANATION(4_000),
    SOURCE(300),
    TAG(50),
    FLAG_NOTE(2_000),
    FLAG_REFERENCE(300),
    ;

    /** Why [value] is not acceptable for this field, or null if it is. */
    fun violation(value: String): Violation? =
        when {
            !allowBlank && value.isBlank() -> Violation(ValidationCode.BLANK, "must not be blank")

            value.length > maxLength -> Violation(ValidationCode.TOO_LONG, "must be at most $maxLength characters")

            value.any(
                ::isForbidden,
            ) -> Violation(ValidationCode.INVALID_CHARACTERS, "must not contain control or bidi formatting characters")

            else -> null
        }

    internal fun requireValid(value: String) {
        violation(value)?.let { throw IllegalArgumentException("${name.lowercase()} ${it.message}") }
    }

    private fun isForbidden(char: Char) =
        (char.isISOControl() && char != '\n' && char != '\t') ||
            char in '\u202A'..'\u202E' ||
            char in '\u2066'..'\u2069' ||
            char in FORBIDDEN_FORMAT_CHARACTERS

    private companion object {
        /** LRM, RLM, ALM (bidi marks), line and paragraph separator. */
        const val FORBIDDEN_FORMAT_CHARACTERS = "\u200E\u200F\u061C\u2028\u2029"
    }
}

/** Count limits per card. */
object CardLimits {
    const val MIN_OPTIONS = 2
    const val MAX_OPTIONS = 10
    const val MAX_TAGS = 20
    const val MAX_FLAGS = 10
    const val MAX_FLAG_LINKS = 3
}
