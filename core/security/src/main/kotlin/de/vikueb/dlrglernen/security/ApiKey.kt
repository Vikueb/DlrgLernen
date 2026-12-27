package de.vikueb.dlrglernen.security

import de.vikueb.dlrglernen.domain.ai.AiProvider

/** An AI provider's API key. [toString] is redacted so the key never ends up in logs or UI state dumps. */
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

        /**
         * The trimmed key, or null unless it starts with a prefix of [provider] (Anthropic `sk-ant-`, Gemini `AIza` or
         * `AQ.`, OpenAI `sk-`) and consists of at most [MAX_LENGTH] printable ASCII characters (no whitespace or control characters).
         */
        fun parse(
            raw: String,
            provider: AiProvider,
        ): ApiKey? = raw.trim().takeIf(provider.format.stored::matches)?.let(::ApiKey)

        /**
         * A key typed or pasted by the user: stricter than [parse] (see [KeyFormat]). Stored keys are read with the
         * tolerant [parse], so tightening this check never makes a stored key unreadable.
         */
        fun parseInput(
            raw: String,
            provider: AiProvider,
        ): ApiKey? = raw.trim().takeIf(provider.format.input::matches)?.let(::ApiKey)

        /**
         * Whether [raw] is an OpenAI admin key (`sk-admin-…`): it manages the whole organisation (users, projects,
         * other keys), far more than the app needs, so [parseInput] refuses it with its own reason.
         */
        fun isAdminKey(
            raw: String,
            provider: AiProvider,
        ): Boolean = provider == AiProvider.OPENAI && raw.trim().startsWith(OPENAI_ADMIN_PREFIX)
    }
}

/** What a provider's keys look like: [stored] is tolerant, [input] checks a typed key. */
private class KeyFormat(
    val stored: Regex,
    val input: Regex,
)

/** Printable ASCII after [prefix], [ApiKey.MAX_LENGTH] characters in all. */
private fun printableAfter(prefix: String) = "${Regex.escape(prefix)}[!-~]{1,${ApiKey.MAX_LENGTH - prefix.length}}"

private const val ANTHROPIC_PREFIX = "sk-ant-"
private const val ANTHROPIC_MIN_INPUT_LENGTH = 20
private const val GEMINI_PREFIX = "AIza"
private const val GEMINI_AUTH_PREFIX = "AQ."

/** `AIza` plus 35 characters: Google's classic API key. */
private const val GEMINI_CLASSIC_REST = 35

/** Auth keys (AI Studio's default since May 2026) have no documented length; this bounds typos, not real keys. */
private const val GEMINI_AUTH_MIN_REST = 20

private val ANTHROPIC_FORMAT =
    KeyFormat(
        stored = Regex(printableAfter(ANTHROPIC_PREFIX)),
        // Letters, digits, `_` and `-`, 20 to 256 characters in all.
        input =
            Regex(
                "$ANTHROPIC_PREFIX[A-Za-z0-9_-]{${ANTHROPIC_MIN_INPUT_LENGTH - ANTHROPIC_PREFIX.length}," +
                    "${ApiKey.MAX_LENGTH - ANTHROPIC_PREFIX.length}}",
            ),
    )

private val GEMINI_FORMAT =
    KeyFormat(
        stored = Regex("${printableAfter(GEMINI_PREFIX)}|${printableAfter(GEMINI_AUTH_PREFIX)}"),
        // Classic keys: `AIza` + 35 of [A-Za-z0-9_-]. Auth keys (`AQ.`) look Base64(url)-encoded, with dots.
        input =
            Regex(
                "$GEMINI_PREFIX[A-Za-z0-9_-]{$GEMINI_CLASSIC_REST}|" +
                    "${Regex.escape(
                        GEMINI_AUTH_PREFIX,
                    )}[A-Za-z0-9._+/=-]{$GEMINI_AUTH_MIN_REST,${ApiKey.MAX_LENGTH - GEMINI_AUTH_PREFIX.length}}",
            ),
    )

private const val OPENAI_PREFIX = "sk-"
private const val OPENAI_ADMIN_PREFIX = "sk-admin-"

/** Project keys (`sk-proj-…`) have about 130–160 characters; the length is not documented, this bounds typos. */
private const val OPENAI_MIN_INPUT_REST = 20

private val OPENAI_FORMAT =
    KeyFormat(
        stored = Regex(printableAfter(OPENAI_PREFIX)),
        // `sk-` + letters, digits, `_` and `-` (also `sk-proj-…`, `sk-svcacct-…`); an Anthropic key is no OpenAI key,
        // and an admin key is refused (see ApiKey.isAdminKey).
        input =
            Regex(
                "(?!$ANTHROPIC_PREFIX|$OPENAI_ADMIN_PREFIX)$OPENAI_PREFIX[A-Za-z0-9_-]{$OPENAI_MIN_INPUT_REST,${ApiKey.MAX_LENGTH - OPENAI_PREFIX.length}}",
            ),
    )

private val AiProvider.format: KeyFormat
    get() =
        when (this) {
            AiProvider.ANTHROPIC -> ANTHROPIC_FORMAT
            AiProvider.GEMINI -> GEMINI_FORMAT
            AiProvider.OPENAI -> OPENAI_FORMAT
            AiProvider.ON_DEVICE -> NO_KEY
        }

/** For providers without a key ([AiProvider.usesKey] false): matches nothing. */
private val NO_KEY = KeyFormat(stored = Regex("(?!)"), input = Regex("(?!)"))
