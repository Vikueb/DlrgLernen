package de.vikueb.dlrglernen.domain.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TrustedMarkdownTest {
    @Test
    fun keepsEveryValidLinkWithTheBlockItAppearsIn() {
        val blocks =
            parseTrustedMarkdown(
                """
                # Datenschutz

                Siehe [Anthropic](https://www.anthropic.com/legal/privacy) und [OpenAI](https://openai.com/policies/privacy-policy/).

                - [Google](https://policies.google.com/privacy)
                - ohne Link, [unsicher](http://example.com)
                """.trimIndent(),
            )

        assertThat(blocks.map { block -> block.links.map { it.label to it.link.url } })
            .containsExactly(
                emptyList<Pair<String, String>>(),
                listOf(
                    "Anthropic" to "https://www.anthropic.com/legal/privacy",
                    "OpenAI" to "https://openai.com/policies/privacy-policy/",
                ),
                listOf("Google" to "https://policies.google.com/privacy"),
                emptyList<Pair<String, String>>(),
            ).inOrder()
        assertThat(blocks.first().block).isEqualTo(ChatBlock.Heading(listOf(ChatSpan("Datenschutz"))))
        assertThat((blocks[1].block as ChatBlock.Paragraph).spans.joinToString("") { it.text }).isEqualTo("Siehe Anthropic und OpenAI.")
    }

    @Test
    fun hasNoLimitOnLinks() {
        val text = (1..8).joinToString(" ") { "[l$it](https://example.org/$it)" }
        assertThat(parseTrustedMarkdown(text).single().links).hasSize(8)
    }
}
