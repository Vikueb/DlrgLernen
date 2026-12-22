package de.vikueb.dlrglernen.domain.document

import de.vikueb.dlrglernen.domain.ai.UntrustedText
import de.vikueb.dlrglernen.domain.generation.chunkText

/**
 * Splits [pages] into passages of at most [maxChars], never across a page boundary, with the split preferences of
 * [chunkText]. The text is cleaned first: invisible characters removed, words hyphenated at a line end joined,
 * runs of spaces and blank lines shortened; text extracted from a [pdf] also gets its split ligatures joined. Blank
 * pages give no passage.
 */
fun splitPassages(
    pages: List<SourcePage>,
    maxChars: Int = MAX_PASSAGE_CHARS,
    pdf: Boolean = false,
): List<PassageDraft> {
    var ordinal = 0
    return pages.flatMap { page ->
        val text = clean(page.text, pdf)
        if (text.isEmpty()) {
            emptyList()
        } else {
            checkNotNull(chunkText(text, maxChars, Int.MAX_VALUE))
                .map(String::trim)
                .filter(String::isNotEmpty)
                .map { PassageDraft(ordinal++, page.index, page.label, it) }
        }
    }
}

/** "fi"/"fl" ligatures that PDF text extraction returns with a space after them ("Schutzrefl exe"). */
private val SPLIT_LIGATURE = Regex("(?<=\\p{L})(f[il]) (?=\\p{Ll})")

/** Conjunctions after a suspended hyphen ("Ein- und Ausatmung"): the hyphen is not a line-end hyphenation. */
private const val CONJUNCTION = "(?:und|oder|bis|sowie)\\b"
private val SUSPENDED_HYPHEN = Regex("-\\n[ \\t]*(?=$CONJUNCTION)")
private val SPLIT_WORD = Regex("(\\p{Ll})-\\n[ \\t]*(?!$CONJUNCTION)(\\p{Ll})")
private val HYPHEN_AT_LINE_END = Regex("-\\n[ \\t]*")
private val SPACES = Regex("[ \\t]+")
private val SPACE_AROUND_LINE_BREAK = Regex(" ?\\n ?")
private val BLANK_LINES = Regex("\\n{3,}")

private fun clean(
    text: String,
    pdf: Boolean,
): String =
    UntrustedText
        .sanitize(text.replace('\u000C', '\n').replace('\r', '\n'))
        .replace(SUSPENDED_HYPHEN, "- ")
        .replace(SPLIT_WORD, "$1$2")
        .let { if (pdf) it.replace(SPLIT_LIGATURE, "$1") else it }
        .replace(HYPHEN_AT_LINE_END, "-")
        .replace(SPACES, " ")
        .replace(SPACE_AROUND_LINE_BREAK, "\n")
        .replace(BLANK_LINES, "\n\n")
        .trim()

/** A number (1–9999) alone on a line or before or after the running head ("22 Sanitätsausbildung A"). */
private val PAGE_NUMBER = Regex("([1-9]\\d{0,3})|([1-9]\\d{0,3})\\s+\\D.*|.*\\D\\s+([1-9]\\d{0,3})")
private const val EDGE_LINES = 3

/** Longer lines are body text, not a header or footer (and are not run through [PAGE_NUMBER]). */
private const val MAX_EDGE_LINE_CHARS = 120

/** The page number candidates in the first and last [EDGE_LINES] lines of [page]. */
private fun pageNumberCandidates(page: String): List<Int> {
    val lines = page.lines().map(String::trim).filter(String::isNotEmpty)
    return (lines.take(EDGE_LINES) + lines.takeLast(EDGE_LINES)).filter { it.length <= MAX_EDGE_LINE_CHARS }.mapNotNull { line ->
        PAGE_NUMBER
            .matchEntire(line)
            ?.groupValues
            ?.drop(1)
            ?.firstOrNull(String::isNotEmpty)
            ?.toInt()
    }
}

/**
 * Printed page numbers of a document's [pages]: a candidate counts only if it fits the numbering most pages share
 * (printed number minus page position), so a figure label ("12" under a picture) is not taken for a page number.
 * Pages without a fitting number get null.
 */
fun printedPageLabels(pages: List<String>): List<String?> {
    val candidates = pages.map(::pageNumberCandidates)
    val offsets = candidates.flatMapIndexed { index, numbers -> numbers.map { it - index }.distinct() }
    val (offset, count) =
        offsets
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.toPair() ?: return pages.map { null }
    val pagesWithNumbers = candidates.count { it.isNotEmpty() }
    if (count < 2 || count * 2 < pagesWithNumbers) return pages.map { null }
    return candidates.mapIndexed { index, numbers -> numbers.firstOrNull { it - index == offset }?.toString() }
}

private val ANCHOR = Regex("(?:\\bS\\.|\\bSeiten?)\\s*(\\d{1,4})", RegexOption.IGNORE_CASE)

/** The page a card's source reference names ("Kapitel 1 – DLRG, S. 5" → "5"), or null. */
fun anchorPage(sourceReference: String?): String? = sourceReference?.let { ANCHOR.find(it)?.groupValues?.get(1) }
