package de.vikueb.dlrglernen.domain.ai

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import de.vikueb.dlrglernen.domain.ai.ChatBlock.Code
import de.vikueb.dlrglernen.domain.ai.ChatBlock.Deviation
import de.vikueb.dlrglernen.domain.ai.ChatBlock.Heading
import de.vikueb.dlrglernen.domain.ai.ChatBlock.ListItem
import de.vikueb.dlrglernen.domain.ai.ChatBlock.Paragraph
import de.vikueb.dlrglernen.domain.model.SourceLink
import org.junit.Test

class ChatMarkdownTest {
    private fun plain(text: String) = ChatSpan(text)

    private fun blocks(text: String) = parseChatMarkdown(text).blocks

    @Test
    fun paragraphsAreSeparatedByBlankLinesAndKeepLineBreaks() {
        assertThat(blocks("Erste Zeile\nzweite Zeile\n\n\nNeuer Absatz"))
            .containsExactly(Paragraph(listOf(plain("Erste Zeile\nzweite Zeile"))), Paragraph(listOf(plain("Neuer Absatz"))))
            .inOrder()
    }

    @Test
    fun boldItalicAndCodeSpans() {
        assertThat(blocks("Ein **fettes** und *kursives* und _auch kursives_ `code` Wort"))
            .containsExactly(
                Paragraph(
                    listOf(
                        plain("Ein "),
                        ChatSpan("fettes", bold = true),
                        plain(" und "),
                        ChatSpan("kursives", italic = true),
                        plain(" und "),
                        ChatSpan("auch kursives", italic = true),
                        plain(" "),
                        ChatSpan("code", code = true),
                        plain(" Wort"),
                    ),
                ),
            )
    }

    @Test
    fun italicInsideBold() {
        assertThat(blocks("**a *b* c**"))
            .containsExactly(
                Paragraph(listOf(ChatSpan("a ", bold = true), ChatSpan("b", bold = true, italic = true), ChatSpan(" c", bold = true))),
            )
    }

    @Test
    fun unmatchedMarkersAndSnakeCaseStayLiteral() {
        assertThat(blocks("2 * 3 = 6, **offen und snake_case_name und `offen")).containsExactly(
            Paragraph(listOf(plain("2 * 3 = 6, **offen und snake_case_name und `offen"))),
        )
    }

    @Test
    fun headingsUpToLevelThree() {
        assertThat(blocks("# Eins\n## **Zwei**\n### Drei\n#### Vier"))
            .containsExactly(
                Heading(listOf(plain("Eins"))),
                Heading(listOf(ChatSpan("Zwei", bold = true))),
                Heading(listOf(plain("Drei"))),
                Paragraph(listOf(plain("#### Vier"))),
            ).inOrder()
    }

    @Test
    fun bulletAndNumberedListsAreFlat() {
        assertThat(blocks("Liste:\n- eins\n* zwei\n    - tiefer\n1. erstens\n12. zwölftens"))
            .containsExactly(
                Paragraph(listOf(plain("Liste:"))),
                ListItem("•", listOf(plain("eins"))),
                ListItem("•", listOf(plain("zwei"))),
                ListItem("•", listOf(plain("tiefer"))),
                ListItem("1.", listOf(plain("erstens"))),
                ListItem("12.", listOf(plain("zwölftens"))),
            ).inOrder()
    }

    @Test
    fun codeBlocksKeepTheirTextVerbatim() {
        assertThat(blocks("Vorher\n```kotlin\nval a = **b**\n\nx\n```\nNachher"))
            .containsExactly(Paragraph(listOf(plain("Vorher"))), Code("val a = **b**\n\nx"), Paragraph(listOf(plain("Nachher"))))
            .inOrder()
    }

    @Test
    fun anUnclosedCodeBlockRunsToTheEnd() {
        assertThat(blocks("```\nnoch im Strea")).containsExactly(Code("noch im Strea"))
    }

    @Test
    fun validLinksShowTheirTextAndAreCollected() {
        val parsed = parseChatMarkdown("Siehe [DLRG](https://dlrg.de/p) und [ERC](https://www.erc.edu/x).")

        assertThat(parsed.blocks).containsExactly(Paragraph(listOf(plain("Siehe DLRG und ERC."))))
        assertThat(parsed.links).containsExactly(SourceLink("https://dlrg.de/p"), SourceLink("https://www.erc.edu/x")).inOrder()
    }

    @Test
    fun unsafeLinksShowOnlyTheirText() {
        val parsed = parseChatMarkdown("[a](http://a.de) [b](javascript:alert(1)) [c](https://user@evil.de/) [d](https://)")

        assertThat(parsed.blocks).containsExactly(Paragraph(listOf(plain("a b c d"))))
        assertThat(parsed.links).isEmpty()
    }

    @Test
    fun anthropicLookalikesShowOnlyTheirTextButTheOfficialHostsAreKept() {
        val lookalikes =
            listOf(
                "https://console-anthropic.com/settings/keys",
                "https://anthropic.com.evil.example/",
                "https://claude-platform.help/keys",
                "https://ANTHROPIC.support/",
                "https://platform.claude.com.keys.example/",
                "https://claude.ai/",
            )
        val official =
            listOf(
                "https://console.anthropic.com/settings/keys",
                "https://platform.claude.com/keys/api-keys",
                "https://docs.anthropic.com/de/",
                "https://www.anthropic.com/legal/privacy",
            )
        val parsed = parseChatMarkdown((lookalikes + official).joinToString(" ") { "[k]($it)" })

        assertThat(parsed.links.map { it.url }).containsExactlyElementsIn(official.take(MAX_CHAT_LINKS)).inOrder()
    }

    @Test
    fun geminiLookalikesShowOnlyTheirTextButGooglesHostsAreKept() {
        val lookalikes =
            listOf(
                "https://aistudio-google.com/apikey",
                "https://gemini-api.help/keys",
                "https://aistudio.google.com.evil.example/",
                "https://GEMINI.support/",
                "https://google-keys.example/",
                "https://makersuite.example/app/apikey",
                "https://generativelanguage.example.com/",
                "https://ai-studio.example/",
                // User-hosted pages under Google's domain: only the exact hosts below are Google's own key pages.
                "https://sites.google.com/view/api-key",
                "https://generativelanguage.googleapis.com/v1beta/models",
            )
        val official =
            listOf(
                "https://aistudio.google.com/apikey",
                "https://ai.google.dev/gemini-api/terms",
                "https://gemini.google.com/",
            )
        val parsed = parseChatMarkdown((lookalikes + official).joinToString(" ") { "[k]($it)" })

        assertThat(parsed.links.map { it.url }).containsExactlyElementsIn(official).inOrder()
    }

    @Test
    fun openAiLookalikesShowOnlyTheirTextButOpenAisHostsAreKept() {
        val lookalikes =
            listOf(
                "https://platform-openai.com/api-keys",
                "https://openai.com.evil.example/",
                "https://OPENAI.support/",
                "https://chatgpt-keys.example/",
                "https://api.openai.com/v1/models",
                "https://help.openai.com.example/",
            )
        val official =
            listOf(
                "https://platform.openai.com/api-keys",
                "https://developers.openai.com/api/docs/pricing",
                "https://openai.com/policies/services-agreement/",
            )
        val parsed = parseChatMarkdown((lookalikes + official).joinToString(" ") { "[k]($it)" })

        assertThat(parsed.links.map { it.url }).containsExactlyElementsIn(official).inOrder()
    }

    @Test
    fun atMostFiveDistinctLinks() {
        val text = (1..7).joinToString(" ") { "[l$it](https://a$it.de)" } + " [again](https://a1.de)"

        assertThat(parseChatMarkdown(text).links.map { it.host }).containsExactly("a1.de", "a2.de", "a3.de", "a4.de", "a5.de").inOrder()
    }

    @Test
    fun imagesShowOnlyTheirAltTextAndBareUrlsStayPlain() {
        val parsed = parseChatMarkdown("![Bild der Lage](https://a.de/x.png) https://dlrg.de")

        assertThat(parsed.blocks).containsExactly(Paragraph(listOf(plain("Bild der Lage https://dlrg.de"))))
        assertThat(parsed.links).isEmpty()
    }

    @Test
    fun htmlTablesAndQuotesAreLiteral() {
        assertThat(blocks("<b>a</b>\n| x | y |\n> Zitat"))
            .containsExactly(Paragraph(listOf(plain("<b>a</b>\n| x | y |\n> Zitat"))))
    }

    @Test
    fun deviationBlocksContainTheirOwnMarkdown() {
        val parsed = parseChatMarkdown("Text\n:::abweichung\nNach **ERC** gilt:\n- 30:2\n[ERC](https://erc.edu)\n:::\nEnde")

        assertThat(parsed.blocks)
            .containsExactly(
                Paragraph(listOf(plain("Text"))),
                Deviation(
                    listOf(
                        Paragraph(listOf(plain("Nach "), ChatSpan("ERC", bold = true), plain(" gilt:"))),
                        ListItem("•", listOf(plain("30:2"))),
                        Paragraph(listOf(plain("ERC"))),
                    ),
                ),
                Paragraph(listOf(plain("Ende"))),
            ).inOrder()
        assertThat(parsed.links).containsExactly(SourceLink("https://erc.edu"))
    }

    @Test
    fun anUnclosedDeviationRunsToTheEndAndEmptyOnesAreDropped() {
        assertThat(blocks(":::abweichung\n\n:::\nA\n:::abweichung\nim Strea"))
            .containsExactly(Paragraph(listOf(plain("A"))), Deviation(listOf(Paragraph(listOf(plain("im Strea"))))))
            .inOrder()
    }

    @Test
    fun emptyTextHasNoBlocks() {
        assertThat(parseChatMarkdown(" \n\n").blocks).isEmpty()
    }

    /**
     * Ten times the longest answer, made of unclosed markers. Linear parsing takes milliseconds; the old quadratic
     * parser took seconds per input. The bound is generous, so slow CI runners do not make this flaky.
     */
    @Test
    fun pathologicalInputParsesInLinearTime() {
        val size = 10 * ChatLimits.MAX_ANSWER_CHARS
        val inputs =
            listOf("[", "[a](", "*a ", "_a ", "a_", "**a ", "`").map { it.repeat(size / it.length) } +
                ("[a]".repeat(size / 3) + "](x)")
        for (input in inputs) {
            val started = System.nanoTime()
            parseChatMarkdown(input)
            val millis = (System.nanoTime() - started) / 1_000_000
            assertWithMessage(input.take(8)).that(millis).isLessThan(2_000L)
        }
    }

    @Test
    fun linksAndEmphasisStillWorkAfterUnclosedMarkers() {
        val parsed = parseChatMarkdown("[x *y [Leitlinie](https://dlrg.de/a) und *z*")
        assertThat(parsed.links.map { it.url }).containsExactly("https://dlrg.de/a")
        assertThat((parsed.blocks.single() as ChatBlock.Paragraph).spans)
            // Like before: the first "[" on the line opens the label.
            .containsExactly(plain("x *y [Leitlinie und "), ChatSpan("z", italic = true))
            .inOrder()
    }
}
