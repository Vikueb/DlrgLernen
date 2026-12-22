package de.vikueb.dlrglernen.domain.generation

/** Pages of a PDF chunk: few enough for one answer of cards, many enough to keep the number of requests small. */
const val PDF_CHUNK_PAGES = 20

/** Characters of a text chunk (roughly 13 PDF pages of prose). */
const val TEXT_CHUNK_CHARS = 40_000

/** More chunks mean a document that should be split by the user (and a run of many minutes). */
const val MAX_TEXT_CHUNKS = 30

/** The 1-based page ranges of a PDF with [pageCount] pages, [PDF_CHUNK_PAGES] each: 82 pages → 1–20 … 81–82. */
fun pdfChunks(pageCount: Int): List<IntRange> = (1..pageCount step PDF_CHUNK_PAGES).map { it..minOf(it + PDF_CHUNK_PAGES - 1, pageCount) }

/**
 * Splits [text] into chunks of at most [maxChars] characters, or returns null if more than [maxChunks] are needed.
 * A chunk ends preferably before a Markdown heading (a line starting with `#`), else after a blank line, else after
 * a sentence end, else at whitespace, within the second half of the allowed length; otherwise it is cut hard, never
 * inside a surrogate pair. Concatenating the chunks gives [text] again.
 */
fun chunkText(
    text: String,
    maxChars: Int = TEXT_CHUNK_CHARS,
    maxChunks: Int = MAX_TEXT_CHUNKS,
): List<String>? {
    val chunks = mutableListOf<String>()
    var start = 0
    while (start < text.length) {
        if (chunks.size == maxChunks) return null
        val end = if (text.length - start <= maxChars) text.length else splitPoint(text, start, start + maxChars)
        chunks += text.substring(start, end)
        start = end
    }
    return chunks
}

/** Where to end the chunk starting at [start] that must end by [limit] (exclusive); always after [start]. */
private fun splitPoint(
    text: String,
    start: Int,
    limit: Int,
): Int {
    val earliest = start + (limit - start) / 2
    // Only the part a split may end in (matches start at earliest anyway): linear in the text, not quadratic.
    val window = text.substring(earliest, limit)
    SEPARATORS.forEach { separator ->
        val found = separator.findAll(window).lastOrNull()
        if (found != null) return earliest + found.range.last + 1
    }
    return if (text[limit - 1].isHighSurrogate() && limit - 1 > start) limit - 1 else limit
}

/** Split preferences; a chunk ends right after the match. */
private val SEPARATORS =
    listOf(
        // A line break followed by a heading: the heading starts the next chunk.
        Regex("\n(?=#)"),
        Regex("\n[ \t]*\n"),
        Regex("[.!?:;][ \t\n]+"),
        Regex("\\s+"),
    )
