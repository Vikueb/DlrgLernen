package de.vikueb.dlrglernen.security

/** An Anthropic API key. [toString] is redacted so the key never ends up in logs or UI state dumps. */
@JvmInline
value class ApiKey private constructor(
    val value: String,
) {
    override fun toString() = "ApiKey(redacted)"

    companion object {
        const val MAX_LENGTH = 256
        private val PATTERN = Regex("[!-~]{1,$MAX_LENGTH}")

        /** The trimmed key, or null if it is blank, too long or contains whitespace, control or non-ASCII characters. */
        fun parse(raw: String): ApiKey? = raw.trim().takeIf(PATTERN::matches)?.let(::ApiKey)
    }
}
