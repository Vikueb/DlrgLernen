package de.vikueb.dlrglernen.domain.model

/**
 * Rules for every user-visible text, shared by the domain model, the deck file reader and the UI.
 * Lengths count UTF-16 code units (Kotlin `String.length`). Line breaks and tabs are allowed; [InvisibleCharacters]
 * (other control characters, bidi controls, zero-width and tag characters) and the Unicode line and paragraph
 * separators are not, except soft hyphens and zero-width joiners (emoji sequences such as 👩‍⚕️). Rejected rather than
 * removed: deck files are authored, so a clear error beats silently changed text.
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

            hasForbiddenCharacter(
                value,
            ) -> Violation(ValidationCode.INVALID_CHARACTERS, "must not contain control or invisible formatting characters")

            else -> null
        }

    internal fun requireValid(value: String) {
        violation(value)?.let { throw IllegalArgumentException("${name.lowercase()} ${it.message}") }
    }

    private fun hasForbiddenCharacter(value: String) =
        value.any { it in SEPARATORS } || InvisibleCharacters.pattern.findAll(value).any { it.value !in ALLOWED_INVISIBLE }

    private companion object {
        /** Line and paragraph separator. */
        const val SEPARATORS = "\u2028\u2029"

        /** Soft hyphen and zero-width joiner. */
        val ALLOWED_INVISIBLE = setOf("\u00AD", "\u200D")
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
