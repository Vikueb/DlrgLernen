package de.vikueb.dlrglernen.security

/** An Anthropic API key. [toString] is redacted so the key never ends up in logs or UI state dumps. */
@JvmInline
value class ApiKey private constructor(
    val value: String,
) {
    override fun toString() = "ApiKey(redacted)"

    companion object {
        const val MAX_LENGTH = 256
        private const val PREFIX = "sk-ant-"
        private val PATTERN = Regex("$PREFIX[!-~]{1,${MAX_LENGTH - PREFIX.length}}")

        /**
         * The trimmed key, or null unless it starts with `sk-ant-` and consists of at most [MAX_LENGTH] printable ASCII
         * characters (no whitespace or control characters).
         */
        fun parse(raw: String): ApiKey? = raw.trim().takeIf(PATTERN::matches)?.let(::ApiKey)
    }
}
