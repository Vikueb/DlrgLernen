package de.vikueb.dlrglernen.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ApiKeyTest {
    @Test
    fun parsesATrimmedKey() {
        assertThat(ApiKey.parse("  sk-ant-api03-abc_DEF\n")?.value).isEqualTo("sk-ant-api03-abc_DEF")
    }

    @Test
    fun acceptsPrintableAsciiUpToTheMaximumLength() {
        assertThat(ApiKey.parse("sk-ant-" + "!".repeat(ApiKey.MAX_LENGTH - 7))).isNotNull()
    }

    @Test
    fun rejectsBlankTooLongWhitespaceControlAndNonAsciiInput() {
        listOf("", "   ", "a".repeat(ApiKey.MAX_LENGTH + 1), "sk ant", "sk\tant", "sk\u0000ant", "sk-änt", "sk‮ant")
            .forEach { assertThat(ApiKey.parse(it)).isNull() }
    }

    @Test
    fun requiresTheAnthropicKeyPrefix() {
        listOf("sk-ant-", "sk-abc", "ant-sk-abc", "SK-ANT-abc").forEach { assertThat(ApiKey.parse(it)).isNull() }
    }

    @Test
    fun toStringNeverRevealsTheKey() {
        val key = checkNotNull(ApiKey.parse("sk-ant-secret"))

        assertThat(key.toString()).doesNotContain("secret")
        assertThat("$key").doesNotContain("secret")
        assertThat(listOf(key).toString()).doesNotContain("secret")
    }

    @Test
    fun suffixIsTheLastFourCharacters() {
        assertThat(ApiKey.parse("sk-ant-api03-xyzAB12")?.suffix).isEqualTo("AB12")
    }
}
