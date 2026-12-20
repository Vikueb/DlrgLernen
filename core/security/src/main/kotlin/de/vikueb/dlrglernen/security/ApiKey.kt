package de.vikueb.dlrglernen.security

/** An Anthropic API key. [toString] is redacted so the key never ends up in logs or UI state dumps. */
@JvmInline
value class ApiKey private constructor(
    val value: String,
) {
    override fun toString() = "ApiKey(redacted)"

    /** The last [SUFFIX_LENGTH] characters: all the UI ever shows of a stored key. */
    val suffix: String get() = value.takeLast(SUFFIX_LENGTH)

    companion object {
        const val MAX_LENGTH = 256
        const val SUFFIX_LENGTH = 4
        private const val PREFIX = "sk-ant-"
        private const val MIN_INPUT_LENGTH = 20
        private val PATTERN = Regex("$PREFIX[!-~]{1,${MAX_LENGTH - PREFIX.length}}")
        private val INPUT_PATTERN = Regex("$PREFIX[A-Za-z0-9_-]{${MIN_INPUT_LENGTH - PREFIX.length},${MAX_LENGTH - PREFIX.length}}")

        /**
         * The trimmed key, or null unless it starts with `sk-ant-` and consists of at most [MAX_LENGTH] printable ASCII
         * characters (no whitespace or control characters).
         */
        fun parse(raw: String): ApiKey? = raw.trim().takeIf(PATTERN::matches)?.let(::ApiKey)

        /**
         * A key typed or pasted by the user: stricter than [parse], `sk-ant-` followed by letters, digits, `_` and
         * `-`, [MIN_INPUT_LENGTH] to [MAX_LENGTH] characters in all. Stored keys are read with the tolerant [parse], so
         * tightening this check never makes a stored key unreadable.
         */
        fun parseInput(raw: String): ApiKey? = raw.trim().takeIf(INPUT_PATTERN::matches)?.let(::ApiKey)
    }
}
