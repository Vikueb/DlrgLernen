package de.vikueb.dlrglernen.security

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiProvider.ANTHROPIC
import de.vikueb.dlrglernen.domain.ai.AiProvider.GEMINI
import de.vikueb.dlrglernen.domain.ai.AiProvider.OPENAI
import org.junit.Test

/** Fake keys only: never a real one. */
private val CLASSIC_GEMINI = "AIza" + "TEST000_abc-DEF".padEnd(35, '0')
private val OPENAI_PROJECT = "sk-proj-TEST000_abc-DEF" + "0".repeat(140)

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
    fun typedOpenAiKeysStartWithSkButAreNoAnthropicKeys() {
        assertThat(ApiKey.parseInput(" $OPENAI_PROJECT\n", OPENAI)?.value).isEqualTo(OPENAI_PROJECT)
        assertThat(ApiKey.parseInput("sk-TEST000" + "a".repeat(40), OPENAI)).isNotNull()
        assertThat(ApiKey.parseInput("sk-svcacct-TEST000" + "a".repeat(40), OPENAI)).isNotNull()
        assertThat(ApiKey.parseInput("sk-" + "a".repeat(20), OPENAI)).isNotNull()
        assertThat(ApiKey.parseInput("sk-" + "a".repeat(ApiKey.MAX_LENGTH - 3), OPENAI)).isNotNull()
        listOf(
            "sk-" + "a".repeat(19),
            "sk-" + "a".repeat(ApiKey.MAX_LENGTH - 2),
            "sk-proj-abc.def" + "0".repeat(20),
            "sk-proj-abc def" + "0".repeat(20),
            "SK-proj-" + "0".repeat(30),
            "sk-ant-api03-abc_DEF-123456789",
            CLASSIC_GEMINI,
        ).forEach { assertThat(ApiKey.parseInput(it, OPENAI)).isNull() }
    }

    @Test
    fun openAiAdminKeysAreRefusedAndRecognised() {
        val admin = "sk-admin-TEST000" + "a".repeat(40)
        assertThat(ApiKey.parseInput(admin, OPENAI)).isNull()
        assertThat(ApiKey.isAdminKey(" $admin\n", OPENAI)).isTrue()
        // Project, service account and legacy user keys stay accepted, and are no admin keys.
        listOf(OPENAI_PROJECT, "sk-svcacct-TEST000" + "a".repeat(40), "sk-TEST000" + "a".repeat(40), "sk-adminTEST000" + "a".repeat(20))
            .forEach {
                assertThat(ApiKey.parseInput(it, OPENAI)).isNotNull()
                assertThat(ApiKey.isAdminKey(it, OPENAI)).isFalse()
            }
        // Only OpenAI has admin keys of this shape.
        assertThat(ApiKey.isAdminKey(admin, ANTHROPIC)).isFalse()
    }

    @Test
    fun openAiKeysNeedTheirPrefix() {
        assertThat(ApiKey.parse("\t$OPENAI_PROJECT ", OPENAI)?.value).isEqualTo(OPENAI_PROJECT)
        assertThat(ApiKey.parse("sk-" + "!".repeat(ApiKey.MAX_LENGTH - 3), OPENAI)).isNotNull()
        listOf("sk-", "sk_abc", "pk-abc", CLASSIC_GEMINI, "sk-a b").forEach { assertThat(ApiKey.parse(it, OPENAI)).isNull() }
        assertThat(ApiKey.parse(OPENAI_PROJECT, ANTHROPIC)).isNull()
        assertThat(ApiKey.parse(OPENAI_PROJECT, GEMINI)).isNull()
    }

    @Test
    fun storedKeysStayReadableEvenIfTheyFailTheStricterInputCheck() {
        assertThat(ApiKey.parse("sk-ant-a!b", ANTHROPIC)).isNotNull()
        assertThat(ApiKey.parse("AIza!b", GEMINI)).isNotNull()
        assertThat(ApiKey.parse("sk-a!b", OPENAI)).isNotNull()
    }

    @Test
    fun theOnDeviceModelTakesNoKey() {
        assertThat(ApiKey.parse("sk-ant-api03-abcdefghijklmnop", AiProvider.ON_DEVICE)).isNull()
        assertThat(ApiKey.parseInput("AIzaSyA1234567890abcdefghijklmnopqrstuv", AiProvider.ON_DEVICE)).isNull()
    }
}
