package de.vikueb.dlrglernen.domain.ai

import de.vikueb.dlrglernen.domain.model.SourceLink

/** A run of text of an AI answer with its inline style. */
data class ChatSpan(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val code: Boolean = false,
)

/** A block of an AI answer, as far as the chat renders Markdown. */
sealed interface ChatBlock {
    data class Paragraph(
        val spans: List<ChatSpan>,
    ) : ChatBlock

    /** `#` to `###`. */
    data class Heading(
        val spans: List<ChatSpan>,
    ) : ChatBlock

    /** One list entry; [marker] is "•" or the number with a dot ("3."). Nested lists are flattened. */
    data class ListItem(
        val marker: String,
        val spans: List<ChatSpan>,
    ) : ChatBlock

    /** A fenced code block, verbatim. */
    data class Code(
        val text: String,
    ) : ChatBlock

    /** A [DeviationMarker] block: a possible deviation of the card from current guidelines. */
    data class Deviation(
        val blocks: List<ChatBlock>,
    ) : ChatBlock
}

/** An AI answer split into [blocks], and the validated [links] it mentions (to be shown separately, never inline). */
data class ChatMarkdown(
    val blocks: List<ChatBlock>,
    val links: List<SourceLink>,
)

/** Links shown below one answer. */
const val MAX_CHAT_LINKS = 5

/** The AI providers' own hosts; an answer may link to these. */
private val PROVIDER_HOSTS =
    setOf(
        "console.anthropic.com",
        "platform.claude.com",
        "docs.anthropic.com",
        "www.anthropic.com",
        "aistudio.google.com",
        "ai.google.dev",
        "gemini.google.com",
        "openai.com",
        "platform.openai.com",
        "developers.openai.com",
    )

/**
 * Words a host posing as an AI provider would contain. "google" covers every other Google host on purpose: some, like
 * `sites.google.com`, serve pages anyone can publish.
 */
private val PROVIDER_WORDS =
    listOf(
        "anthropic",
        "claude",
        "gemini",
        "aistudio",
        "ai-studio",
        "google",
        "makersuite",
        "generativelanguage",
        "openai",
        "chatgpt",
    )

/**
 * A host naming an AI provider ([PROVIDER_WORDS]) that is not exactly one of [PROVIDER_HOSTS] (no subdomains): a
 * manipulated answer could use it to phish for the API key ("enter your key at console-anthropic.com"). Lookalikes
 * such as `openai-billing.com`, `chatgpt-login.net` or `platform.openai.com.example.net` are dropped; so are the
 * providers' own help pages on other subdomains (e.g. `help.openai.com`), a deliberate trade-off: a key prompt there
 * cannot be told apart from a fake one.
 */
private fun SourceLink.mimicsProvider() = host !in PROVIDER_HOSTS && PROVIDER_WORDS.any { it in host }

/**
 * Parses the safe Markdown subset of the card chat. AI answers are untrusted, so everything outside the subset stays
 * literal text: HTML, tables, quotes, bare URLs. Links keep only their text inline; their URL is collected into
 * [ChatMarkdown.links] if it is a valid [SourceLink] and does not pose as an AI provider (at most [MAX_CHAT_LINKS],
 * distinct). Images show their alt
 * text. Incomplete markup (e.g. while streaming) stays literal, an unclosed code or deviation block runs to the end.
 */
fun parseChatMarkdown(text: String): ChatMarkdown {
    val links = mutableListOf<LabeledLink>()
    val inline = InlineParser(links, MAX_CHAT_LINKS) { !it.mimicsProvider() }
    val blocks =
        splitGuidelineDeviations(text).mapNotNull { segment ->
            val parsed = parseBlocks(segment.text, inline)
            when {
                segment is AnswerSegment.Text -> parsed
                parsed.isEmpty() -> null
                else -> listOf(ChatBlock.Deviation(parsed))
            }
        }
    return ChatMarkdown(blocks.flatten(), links.map(LabeledLink::link))
}

private val HEADING = Regex("#{1,3} +(.+)")
private val BULLET = Regex("\\s*[-*] +(.+)")
private val NUMBERED = Regex("\\s*(\\d{1,3})\\. +(.+)")
private const val FENCE = "```"

/** A Markdown link: its text and its validated target. */
data class LabeledLink(
    val label: String,
    val link: SourceLink,
)

/** A block of a trusted text shipped with the app (e.g. the privacy notice) with the links in it, in order. */
data class LinkedBlock(
    val block: ChatBlock,
    val links: List<LabeledLink>,
)

/**
 * Parses trusted Markdown bundled with the app in the chat's subset. Unlike an AI answer, every valid link is kept
 * (also the providers' own pages, without limit) and stays with the block it appears in; invalid ones are dropped.
 */
fun parseTrustedMarkdown(text: String): List<LinkedBlock> {
    val links = mutableListOf<LabeledLink>()
    val result = mutableListOf<LinkedBlock>()
    parseBlocks(text, InlineParser(links, Int.MAX_VALUE) { true }) { block ->
        result += LinkedBlock(block, links.toList())
        links.clear()
    }
    return result
}

/** Splits [text] into blocks; [added] sees each block right after its inline text was parsed. */
private fun parseBlocks(
    text: String,
    inline: InlineParser,
    added: (ChatBlock) -> Unit = {},
): List<ChatBlock> {
    val blocks = mutableListOf<ChatBlock>()

    fun add(block: ChatBlock) {
        blocks += block
        added(block)
    }

    val paragraph = mutableListOf<String>()
    var code: MutableList<String>? = null

    fun flushParagraph() {
        if (paragraph.any(String::isNotBlank)) add(ChatBlock.Paragraph(inline.parse(paragraph.joinToString("\n"))))
        paragraph.clear()
    }

    fun flushCode(lines: List<String>) {
        val verbatim = lines.joinToString("\n").trim('\n')
        if (verbatim.isNotBlank()) add(ChatBlock.Code(verbatim))
    }

    for (line in text.lines()) {
        val open = code
        if (open != null) {
            if (line.trim().startsWith(FENCE)) flushCode(open).also { code = null } else open += line
            continue
        }
        val heading = HEADING.matchEntire(line.trim())
        val bullet = BULLET.matchEntire(line)
        val numbered = NUMBERED.matchEntire(line)
        when {
            line.trim().startsWith(FENCE) -> {
                flushParagraph()
                code = mutableListOf()
            }

            line.isBlank() -> {
                flushParagraph()
            }

            heading != null -> {
                flushParagraph()
                add(ChatBlock.Heading(inline.parse(heading.groupValues[1].trim())))
            }

            bullet != null -> {
                flushParagraph()
                add(ChatBlock.ListItem("•", inline.parse(bullet.groupValues[1].trim())))
            }

            numbered != null -> {
                flushParagraph()
                add(ChatBlock.ListItem("${numbered.groupValues[1]}.", inline.parse(numbered.groupValues[2].trim())))
            }

            else -> {
                paragraph += line
            }
        }
    }
    flushParagraph()
    code?.let(::flushCode)
    return blocks
}

/** Inline Markdown: `**bold**`, `*italic*`, `_italic_`, `` `code` ``, `[text](url)` and `![alt](url)`. */
private class InlineParser(
    private val links: MutableList<LabeledLink>,
    private val maxLinks: Int,
    private val keep: (SourceLink) -> Boolean,
) {
    fun parse(text: String): List<ChatSpan> = merge(parse(text, Style()))

    private data class Style(
        val bold: Boolean = false,
        val italic: Boolean = false,
    )

    private fun parse(
        text: String,
        style: Style,
    ): List<ChatSpan> {
        val spans = mutableListOf<ChatSpan>()
        val literal = StringBuilder()

        fun flush() {
            if (literal.isNotEmpty()) spans += ChatSpan(literal.toString(), style.bold, style.italic)
            literal.clear()
        }

        val scan = Scan(text)
        var i = 0
        while (i < text.length) {
            val end = markupEnd(scan, i)
            if (end == null) {
                // A literal "**" is kept whole, so its second star does not start italic text.
                val length = if (text.startsWith("**", i)) 2 else 1
                literal.append(text, i, i + length)
                i += length
                continue
            }
            flush()
            spans += markup(text, i, end, style)
            i = end
        }
        flush()
        return spans
    }

    /** Where the markup starting at [start] ends (exclusive), or null if there is none. */
    private fun markupEnd(
        scan: Scan,
        start: Int,
    ): Int? {
        val text = scan.text
        val c = text[start]
        return when {
            c == '`' -> {
                scan.backtick
                    .after(start + 1)
                    .takeIf { it > start + 1 }
                    ?.plus(1)
            }

            text.startsWith("**", start) -> {
                scan.strong
                    .after(start + 2)
                    .takeIf { it > start + 2 }
                    ?.plus(2)
            }

            c == '*' -> {
                emphasisEnd(scan, start, scan.star, wordBound = false)
            }

            c == '_' -> {
                emphasisEnd(scan, start, scan.underscore, wordBound = true)
            }

            text.startsWith("![", start) -> {
                linkEnd(scan, start + 1)
            }

            c == '[' -> {
                linkEnd(scan, start)
            }

            else -> {
                null
            }
        }
    }

    private fun markup(
        text: String,
        start: Int,
        end: Int,
        style: Style,
    ): List<ChatSpan> =
        when {
            text[start] == '`' -> {
                listOf(ChatSpan(text.substring(start + 1, end - 1), style.bold, style.italic, code = true))
            }

            text.startsWith("**", start) -> {
                parse(text.substring(start + 2, end - 2), style.copy(bold = true))
            }

            text[start] == '*' || text[start] == '_' -> {
                parse(text.substring(start + 1, end - 1), style.copy(italic = true))
            }

            text[start] == '!' -> {
                listOf(ChatSpan(text.substring(start + 2, text.indexOf("](", start)), style.bold, style.italic))
            }

            else -> {
                val labelEnd = text.indexOf("](", start)
                collect(text.substring(start + 1, labelEnd), text.substring(labelEnd + 2, end - 1))
                parse(text.substring(start + 1, labelEnd), style)
            }
        }

    /** `*a*` or `_a_`: no space inside the markers; `_` only at word boundaries, so snake_case stays literal. */
    private fun emphasisEnd(
        scan: Scan,
        start: Int,
        closer: NextMatch,
        wordBound: Boolean,
    ): Int? {
        val text = scan.text
        if (start + 1 >= text.length || text[start + 1].isWhitespace()) return null
        if (wordBound && start > 0 && text[start - 1].isLetterOrDigit()) return null
        return closer.after(start + 2).takeIf { it != -1 }?.plus(1)
    }

    /** `[label](url)` on one line, the URL with balanced parentheses and at most [SourceLink.MAX_LENGTH] long. */
    private fun linkEnd(
        scan: Scan,
        start: Int,
    ): Int? {
        val text = scan.text
        val labelEnd = scan.linkMiddle.after(start)
        val lineEnd = scan.newline.after(start).takeIf { it != -1 } ?: text.length
        if (labelEnd == -1 || labelEnd > lineEnd) return null
        val close = scan.closingParenthesis.after(labelEnd + 2)
        if (close == -1 || close > lineEnd) return null
        var depth = 1
        for (j in labelEnd + 2 until minOf(lineEnd, labelEnd + 2 + SourceLink.MAX_LENGTH + 1)) {
            when (text[j]) {
                '(' -> depth++
                ')' -> if (--depth == 0) return j + 1
            }
        }
        return null
    }

    private fun collect(
        label: String,
        url: String,
    ) {
        if (links.size < maxLinks && SourceLink.violation(url) == null) {
            SourceLink(url).takeIf { link -> links.none { it.link == link } && keep(link) }?.let { links += LabeledLink(label, it) }
        }
    }

    /** Joins neighbouring spans of the same style. */
    private fun merge(spans: List<ChatSpan>): List<ChatSpan> =
        spans.fold(mutableListOf()) { merged, span ->
            val last = merged.lastOrNull()
            if (last != null && last.copy(text = "") == span.copy(text = "")) {
                merged[merged.lastIndex] = last.copy(text = last.text + span.text)
            } else {
                merged += span
            }
            merged
        }
}

/** The markers of one text, each found by a [NextMatch], so parsing stays linear even for unclosed markers. */
private class Scan(
    val text: String,
) {
    val backtick = NextMatch { text.indexOf('`', it) }
    val strong = NextMatch { text.indexOf("**", it) }
    val star = NextMatch { closer(it, '*', wordBound = false) }
    val underscore = NextMatch { closer(it, '_', wordBound = true) }
    val linkMiddle = NextMatch { text.indexOf("](", it) }
    val newline = NextMatch { text.indexOf('\n', it) }
    val closingParenthesis = NextMatch { text.indexOf(')', it) }

    /** A closing marker has no space before it; with [wordBound], no letter or digit after it either. */
    private fun closer(
        from: Int,
        marker: Char,
        wordBound: Boolean,
    ): Int {
        var j = text.indexOf(marker, from)
        while (j != -1) {
            val closes = !text[j - 1].isWhitespace() && (!wordBound || j + 1 == text.length || !text[j + 1].isLetterOrDigit())
            if (closes) return j
            j = text.indexOf(marker, j + 1)
        }
        return -1
    }
}

/**
 * The first position at or after a start where something matches, or -1. Whether a position matches must not depend
 * on the start; then one answer holds for every start up to it, and forward-moving queries scan the text once.
 */
private class NextMatch(
    private val find: (from: Int) -> Int,
) {
    private var from = Int.MAX_VALUE
    private var at = -1

    fun after(start: Int): Int {
        if (start < from || (at != -1 && start > at)) {
            from = start
            at = find(start)
        }
        return at
    }
}
