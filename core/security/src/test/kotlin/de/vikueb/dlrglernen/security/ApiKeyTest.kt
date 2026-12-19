package de.vikueb.dlrglernen.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ApiKeyTest {
    @Test
    fun `parses a trimmed key`() {
        assertThat(ApiKey.parse("  sk-ant-api03-abc_DEF\n")?.value).isEqualTo("sk-ant-api03-abc_DEF")
    }

    @Test
    fun `accepts printable ASCII up to the maximum length`() {
        assertThat(ApiKey.parse("!".repeat(ApiKey.MAX_LENGTH))).isNotNull()
    }

    @Test
    fun `rejects blank, too long, whitespace, control and non-ASCII input`() {
        listOf("", "   ", "a".repeat(ApiKey.MAX_LENGTH + 1), "sk ant", "sk\tant", "sk\u0000ant", "sk-änt", "sk‮ant")
            .forEach { assertThat(ApiKey.parse(it)).isNull() }
    }

    @Test
    fun `toString never reveals the key`() {
        val key = checkNotNull(ApiKey.parse("sk-ant-secret"))

        assertThat(key.toString()).doesNotContain("secret")
        assertThat("$key").doesNotContain("secret")
        assertThat(listOf(key).toString()).doesNotContain("secret")
    }
}
