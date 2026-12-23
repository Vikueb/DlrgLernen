package de.vikueb.dlrglernen.domain.generation

import kotlin.math.ceil

/** The size of a document, all the estimate needs (it is made before anything leaves the device). */
sealed interface SourceSize {
    data class Pdf(
        val pages: Int,
    ) : SourceSize

    /** [chunks] as [chunkText] splits the text (splits at paragraphs can make more than chars / chunk size). */
    data class Text(
        val chars: Int,
        val chunks: Int,
    ) : SourceSize
}

/**
 * Billed tokens of a whole generation run, by price class: [inputTokens] at the base price, [cacheWriteTokens] and
 * [cacheReadTokens] for the cached PDF, [outputTokens] (cards and thinking). [largestPromptTokens] is the longest
 * single request's prompt (some models cost more above a prompt length).
 */
data class TokenEstimate(
    val chunks: Int,
    val inputTokens: Long,
    val cacheWriteTokens: Long,
    val cacheReadTokens: Long,
    val outputTokens: Long,
    val largestPromptTokens: Long,
)

/** System prompt, rules, schema and chunk instruction of one request (rough). */
const val PROMPT_TOKENS = 3_000L

/**
 * Upper end of a PDF page for Claude: 1 500–3 000 text tokens plus up to 1 568 image tokens (docs "PDF support");
 * other providers count pages differently and pass their own value.
 */
const val TOKENS_PER_PDF_PAGE = 4_500L

/** Cards and thinking per page (or page equivalent of text). */
private const val OUTPUT_TOKENS_PER_PAGE = 1_200L

/**
 * Characters of German text per token, on the safe side for current Claude tokenizers (which produce more tokens for
 * the same text than older ones); shared by every local token estimate.
 */
const val CHARS_PER_TOKEN = 2.5

/** Rough tokens of [chars] characters of text, rounded up. */
fun textTokens(chars: Long): Long = ceil(chars / CHARS_PER_TOKEN).toLong()

/** Characters of text per page equivalent. */
private const val CHARS_PER_PAGE = 3_000

/**
 * A local estimate of the tokens a run will cost (docs/design/phase5-import-ui.md §3.2), without any request: a
 * PDF of [pdfPageTokens] per page is part of every chunk's request, written to the prompt cache by the first and read
 * from it by the others; text sends each chunk only once. A run resumed at [fromChunk] (0-based) counts only the
 * chunks from there on.
 */
fun estimateGeneration(
    size: SourceSize,
    pdfPageTokens: Long = TOKENS_PER_PDF_PAGE,
    fromChunk: Int = 0,
): TokenEstimate =
    when (size) {
        is SourceSize.Pdf -> {
            val document = size.pages * pdfPageTokens
            val remaining = pdfChunks(size.pages).drop(fromChunk)
            val chunks = remaining.size
            TokenEstimate(
                chunks = chunks,
                inputTokens = chunks * PROMPT_TOKENS,
                // A resumed run uploads (and caches) the whole document again.
                cacheWriteTokens = document,
                cacheReadTokens = (chunks - 1).coerceAtLeast(0) * document,
                outputTokens = remaining.sumOf { it.last - it.first + 1 } * OUTPUT_TOKENS_PER_PAGE,
                largestPromptTokens = document + PROMPT_TOKENS,
            )
        }

        is SourceSize.Text if fromChunk > 0 -> {
            // The remaining chunks' share of the text (chunks are about equally long).
            val chunks = (size.chunks - fromChunk).coerceAtLeast(0)
            estimateGeneration(SourceSize.Text((size.chars.toLong() * chunks / size.chunks).toInt(), chunks))
        }

        is SourceSize.Text -> {
            val chunks = size.chunks
            TokenEstimate(
                chunks = chunks,
                inputTokens = textTokens(size.chars.toLong()) + chunks * PROMPT_TOKENS,
                cacheWriteTokens = 0,
                cacheReadTokens = 0,
                // Rounded up: even a short note yields some cards.
                outputTokens = (size.chars + CHARS_PER_PAGE - 1L) / CHARS_PER_PAGE * OUTPUT_TOKENS_PER_PAGE,
                largestPromptTokens = textTokens(minOf(size.chars, TEXT_CHUNK_CHARS).toLong()) + PROMPT_TOKENS,
            )
        }
    }
