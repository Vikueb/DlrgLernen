package de.vikueb.dlrglernen.security

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiProvider.ANTHROPIC
import de.vikueb.dlrglernen.domain.ai.AiProvider.GEMINI
import org.junit.Test

/** Fake keys only: never a real one. */
private val CLASSIC_GEMINI = "AIza" + "TEST000_abc-DEF".padEnd(35, '0')

class ApiKeyTest {
    @Test
    fun parsesATrimmedKey() {
        assertThat(ApiKey.parse("  sk-ant-api03-abc_DEF\n", ANTHROPIC)?.value).isEqualTo("sk-ant-api03-abc_DEF")
        assertThat(ApiKey.parse("\t$CLASSIC_GEMINI ", GEMINI)?.value).isEqualTo(CLASSIC_GEMINI)
    }

    @Test
    fun acceptsPrintableAsciiUpToTheMaximumLength() {
        assertThat(ApiKey.parse("sk-ant-" + "!".repeat(ApiKey.MAX_LENGTH - 7), ANTHROPIC)).isNotNull()
        assertThat(ApiKey.parse("AIza" + "!".repeat(ApiKey.MAX_LENGTH - 4), GEMINI)).isNotNull()
        assertThat(ApiKey.parse("AQ." + "!".repeat(ApiKey.MAX_LENGTH - 3), GEMINI)).isNotNull()
        assertThat(ApiKey.parse("AQ." + "!".repeat(ApiKey.MAX_LENGTH - 2), GEMINI)).isNull()
    }

    @Test
    fun rejectsBlankTooLongWhitespaceControlAndNonAsciiInput() {
        listOf("", "   ", "a".repeat(ApiKey.MAX_LENGTH + 1), "sk ant", "sk\tant", "sk\u0000ant", "sk-änt", "sk‮ant")
            .forEach { assertThat(ApiKey.parse(it, ANTHROPIC)).isNull() }
        listOf("AIza ab", "AIza\u0000ab", "AIzaä", "AQ.a\u202Eb")
            .forEach { assertThat(ApiKey.parse(it, GEMINI)).isNull() }
    }

    @Test
    fun requiresTheProvidersKeyPrefix() {
        listOf("sk-ant-", "sk-abc", "ant-sk-abc", "SK-ANT-abc", CLASSIC_GEMINI).forEach { assertThat(ApiKey.parse(it, ANTHROPIC)).isNull() }
        listOf("AIza", "AQ.", "aiza123", "AQabc", "sk-ant-api03-abc").forEach { assertThat(ApiKey.parse(it, GEMINI)).isNull() }
    }

    @Test
    fun toStringNeverRevealsTheKey() {
        val key = checkNotNull(ApiKey.parse("sk-ant-secret", ANTHROPIC))

        assertThat(key.toString()).doesNotContain("secret")
        assertThat("$key").doesNotContain("secret")
        assertThat(listOf(key).toString()).doesNotContain("secret")
    }

    @Test
    fun suffixIsTheLastFourCharacters() {
        assertThat(ApiKey.parse("sk-ant-api03-xyzAB12", ANTHROPIC)?.suffix).isEqualTo("AB12")
    }

    @Test
    fun typedKeysMustLookLikeAnthropicKeys() {
        assertThat(ApiKey.parseInput("  sk-ant-api03-abc_DEF-123\n", ANTHROPIC)?.value).isEqualTo("sk-ant-api03-abc_DEF-123")
        assertThat(ApiKey.parseInput("sk-ant-" + "a".repeat(13), ANTHROPIC)).isNotNull()
        assertThat(ApiKey.parseInput("sk-ant-" + "a".repeat(ApiKey.MAX_LENGTH - 7), ANTHROPIC)).isNotNull()
        listOf(
            "sk-ant-" + "a".repeat(12),
            "sk-ant-" + "a".repeat(ApiKey.MAX_LENGTH - 6),
            "sk-ant-api03-abc!def123",
            "sk-ant-api03-abc.def1234",
            "sk-ant-api03 abcdef1234",
            "sk-abc-api03-abcdef1234",
            CLASSIC_GEMINI,
        ).forEach { assertThat(ApiKey.parseInput(it, ANTHROPIC)).isNull() }
    }

    @Test
    fun typedGeminiKeysAreClassicOrAuthKeys() {
        assertThat(ApiKey.parseInput(" $CLASSIC_GEMINI\n", GEMINI)?.value).isEqualTo(CLASSIC_GEMINI)
        assertThat(ApiKey.parseInput("AQ.Ab" + "c".repeat(18), GEMINI)).isNotNull()
        assertThat(ApiKey.parseInput("AQ.Ab8_x-y.z+/=" + "0".repeat(10), GEMINI)).isNotNull()
        assertThat(ApiKey.parseInput("AQ." + "a".repeat(ApiKey.MAX_LENGTH - 3), GEMINI)).isNotNull()
        listOf(
            CLASSIC_GEMINI.dropLast(1),
            CLASSIC_GEMINI + "0",
            CLASSIC_GEMINI.dropLast(1) + ".",
            "AQ." + "a".repeat(19),
            "AQ." + "a".repeat(ApiKey.MAX_LENGTH - 2),
            "AQ.abc def" + "0".repeat(20),
            "AQ.abc!def" + "0".repeat(20),
            "aq." + "a".repeat(30),
            "sk-ant-api03-abc_DEF-123",
        ).forEach { assertThat(ApiKey.parseInput(it, GEMINI)).isNull() }
    }

    @Test
    fun storedKeysStayReadableEvenIfTheyFailTheStricterInputCheck() {
        assertThat(ApiKey.parse("sk-ant-a!b", ANTHROPIC)).isNotNull()
        assertThat(ApiKey.parse("AIza!b", GEMINI)).isNotNull()
    }
}
