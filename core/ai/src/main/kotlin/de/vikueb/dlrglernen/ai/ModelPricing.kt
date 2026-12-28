package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.generation.SourceSize
import de.vikueb.dlrglernen.domain.generation.TOKENS_PER_PDF_PAGE
import de.vikueb.dlrglernen.domain.generation.TokenEstimate
import de.vikueb.dlrglernen.domain.generation.estimateGeneration
import java.time.YearMonth
import kotlin.math.ceil

/**
 * Prices in US dollars per million tokens. [cacheWrite] is what writing the cache costs: for Anthropic the 1-hour
 * write (2× input) the generation uses, for Gemini the write of its implicit cache, for OpenAI the 30-minute write.
 */
internal data class ModelPrice(
    val input: Double,
    val cacheWrite: Double,
    val cacheRead: Double,
    val output: Double,
)

/** A cost range in euro cents, for "ca. X–Y €". */
data class EuroRange(
    val minCents: Long,
    val maxCents: Long,
)

/**
 * Local cost estimates in euros (card generation, questions with the whole document). All providers bill in US dollars; the prices and the exchange
 * rate are maintained here together (no live rate, no request), see [PRICES_AS_OF].
 */
object ModelPricing {
    /** When [price] and [USD_TO_EUR] were last checked. */
    val PRICES_AS_OF: YearMonth = YearMonth.of(2026, 12)

    /**
     * Euros per US dollar: ECB euro reference rate of 17 December 2026, 1 EUR = 1.0711 USD (published by the Banca
     * d'Italia, bancaditalia.it, "Euro foreign exchange reference rates as of 17 Dec 2026"), rounded.
     */
    const val USD_TO_EUR = 0.93

    /** The estimate is rough: the range spans half to one and a half times the expected cost. */
    private const val LOW = 0.5
    private const val HIGH = 1.5
    private const val CENTS_STEP = 10.0
    private const val TOKENS_PER_MTOK = 1_000_000.0

    /** Haiku costs more for prompts above this length (input of one request, cache reads and writes included). */
    private const val HAIKU_LONG_PROMPT = 100_000L

    /**
     * USD per MTok as of [PRICES_AS_OF] (platform.claude.com/docs/en/about-claude/pricing): base input, 1-hour cache
     * write, cache read, output.
     */
    internal fun price(
        model: AiModelChoice,
        promptTokens: Long,
    ): ModelPrice =
        when (model) {
            AiModelChoice.BALANCED -> {
                ModelPrice(input = 2.0, cacheWrite = 4.0, cacheRead = 0.1, output = 10.0)
            }

            AiModelChoice.THOROUGH -> {
                ModelPrice(input = 4.0, cacheWrite = 8.0, cacheRead = 0.2, output = 20.0)
            }

            AiModelChoice.FAST -> {
                if (promptTokens > HAIKU_LONG_PROMPT) {
                    ModelPrice(input = 0.5, cacheWrite = 1.0, cacheRead = 0.05, output = 2.5)
                } else {
                    ModelPrice(input = 0.1, cacheWrite = 0.2, cacheRead = 0.01, output = 0.5)
                }
            }
        }

    /**
     * Gemini's paid-tier USD per MTok as of [PRICES_AS_OF] (aistudio.google.com/docs/pricing): input, cache write,
     * cache read, output. Its caching is implicit; from 12 January 2027 a cache write on Gemini 4 models (Helium, Neon)
     * costs 1.25× the input price (docs/caching), which the estimate already assumes. Flash-Lite has no surcharge.
     */
    internal fun geminiPrice(model: AiModelChoice): ModelPrice =
        when (model) {
            AiModelChoice.FAST -> ModelPrice(input = 0.30, cacheWrite = 0.30, cacheRead = 0.03, output = 2.50)
            AiModelChoice.BALANCED -> ModelPrice(input = 1.50, cacheWrite = 1.875, cacheRead = 0.075, output = 7.50)
            AiModelChoice.THOROUGH -> ModelPrice(input = 3.00, cacheWrite = 3.75, cacheRead = 0.15, output = 15.00)
        }

    /** OpenAI bills all tokens of a request at its long-context rates above this prompt length (cached included). */
    private const val OPENAI_LONG_PROMPT = 272_000L

    /**
     * OpenAI's standard USD per MTok as of [PRICES_AS_OF] (developers.openai.com/api/docs/pricing): input, 30-minute
     * cache write (1.25× input), cache read, output; long-context rates for prompts over 272 000 tokens.
     */
    internal fun openAiPrice(
        model: AiModelChoice,
        promptTokens: Long,
    ): ModelPrice {
        val long = promptTokens > OPENAI_LONG_PROMPT
        return when (model) {
            AiModelChoice.FAST -> {
                if (long) {
                    ModelPrice(input = 0.20, cacheWrite = 0.25, cacheRead = 0.02, output = 0.75)
                } else {
                    ModelPrice(input = 0.10, cacheWrite = 0.125, cacheRead = 0.01, output = 0.50)
                }
            }

            AiModelChoice.BALANCED -> {
                if (long) {
                    ModelPrice(input = 4.00, cacheWrite = 5.00, cacheRead = 0.20, output = 15.00)
                } else {
                    ModelPrice(input = 2.00, cacheWrite = 2.50, cacheRead = 0.10, output = 10.00)
                }
            }

            AiModelChoice.THOROUGH -> {
                if (long) {
                    ModelPrice(input = 16.00, cacheWrite = 20.00, cacheRead = 0.80, output = 60.00)
                } else {
                    ModelPrice(input = 8.00, cacheWrite = 10.00, cacheRead = 0.40, output = 40.00)
                }
            }
        }
    }

    /**
     * Tokens of one PDF page in a request, at the upper end of [pdfPageTokenRange]: Claude's upper end (text plus page
     * image); Gemini 3/4 at the default `medium` resolution, "about … 560" (aistudio.google.com/docs/document-processing).
     */
    fun pdfPageTokens(provider: AiProvider): Long = pdfPageTokenRange(provider).last

    /**
     * What one PDF page may cost in tokens. OpenAI sends the extracted text and an image of every page
     * (developers.openai.com/api/docs/guides/file-inputs), `detail` `auto` being `high` for GPT-5.6+; the resolution
     * pages are rendered at is not documented. Upper end: the image at the `high` cap of 2 500 patches × 1.2 = 3 000
     * tokens (docs/guides/images-vision) plus up to 1 000 tokens of text. Lower end: the page at PDF's own 72 dpi
     * (A4 595 × 842 px = 19 × 27 patches × 1.2 ≈ 620 tokens) plus about 800 tokens of a dense script page's text.
     */
    fun pdfPageTokenRange(provider: AiProvider): LongRange =
        when (provider) {
            // The on-device model generates no decks; Anthropic's flat rate keeps the function total.
            AiProvider.ANTHROPIC, AiProvider.ON_DEVICE -> TOKENS_PER_PDF_PAGE..TOKENS_PER_PDF_PAGE

            AiProvider.GEMINI -> GEMINI_TOKENS_PER_PDF_PAGE..GEMINI_TOKENS_PER_PDF_PAGE

            AiProvider.OPENAI -> OPENAI_MIN_TOKENS_PER_PDF_PAGE..OPENAI_MAX_TOKENS_PER_PDF_PAGE
        }

    private const val GEMINI_TOKENS_PER_PDF_PAGE = 560L
    private const val OPENAI_MIN_TOKENS_PER_PDF_PAGE = 1_400L
    private const val OPENAI_MAX_TOKENS_PER_PDF_PAGE = 4_000L

    /**
     * The range for generating cards from a document of [size] with [selection]: the lower end from the fewest tokens
     * a PDF page may cost, the upper end from the most ([pdfPageTokenRange]), each with its own long-context rates.
     */
    fun generationRange(
        size: SourceSize,
        selection: AiSelection,
        fromChunk: Int = 0,
    ): EuroRange {
        val pages = pdfPageTokenRange(selection.provider)
        val low = euroRange(estimateGeneration(size, pages.first, fromChunk), selection)
        val high = if (pages.first == pages.last) low else euroRange(estimateGeneration(size, pages.last, fromChunk), selection)
        return EuroRange(low.minCents, high.maxCents)
    }

    /** The expected cost of [estimate] with Anthropic's [model] in US dollars. */
    fun usd(
        estimate: TokenEstimate,
        model: AiModelChoice,
    ): Double = usd(estimate, AiSelection(AiProvider.ANTHROPIC, model))

    /** The expected cost of [estimate] with [selection] in US dollars. */
    fun usd(
        estimate: TokenEstimate,
        selection: AiSelection,
    ): Double {
        val price =
            when (selection.provider) {
                AiProvider.ANTHROPIC -> price(selection.model, estimate.largestPromptTokens)
                AiProvider.GEMINI -> geminiPrice(selection.model)
                AiProvider.OPENAI -> openAiPrice(selection.model, estimate.largestPromptTokens)
                AiProvider.ON_DEVICE -> FREE
            }
        return (
            estimate.inputTokens * price.input +
                estimate.cacheWriteTokens * price.cacheWrite +
                estimate.cacheReadTokens * price.cacheRead +
                estimate.outputTokens * price.output
        ) / TOKENS_PER_MTOK
    }

    /** The range shown to the user: half to one and a half times the converted cost, each rounded up to 10 cents. */
    fun euroRange(
        estimate: TokenEstimate,
        model: AiModelChoice,
    ): EuroRange = euroRange(estimate, AiSelection(AiProvider.ANTHROPIC, model))

    /**
     * [euroRange] with the prices of [selection]'s provider. Gemini's implicit cache is best effort ("no guaranteed
     * retention window or cost savings", aistudio.google.com/docs/caching), and so is OpenAI's (cache keys "don't
     * guarantee a hit", docs/guides/prompt-caching): their upper end assumes that every request misses it and writes
     * the document again.
     */
    fun euroRange(
        estimate: TokenEstimate,
        selection: AiSelection,
    ): EuroRange {
        val worst =
            when (selection.provider) {
                AiProvider.ANTHROPIC -> estimate
                AiProvider.GEMINI, AiProvider.OPENAI -> estimate.withoutCacheHits()
                AiProvider.ON_DEVICE -> return EuroRange(0, 0)
            }
        return EuroRange(roundUp(cents(estimate, selection) * LOW), roundUp(cents(worst, selection) * HIGH))
    }

    private fun cents(
        estimate: TokenEstimate,
        selection: AiSelection,
    ) = usd(estimate, selection) * USD_TO_EUR * 100

    /** Every cache read missed: the tokens are written to the cache again instead. */
    private fun TokenEstimate.withoutCacheHits() = copy(cacheWriteTokens = cacheWriteTokens + cacheReadTokens, cacheReadTokens = 0)

    /** The on-device model costs nothing per token. */
    private val FREE = ModelPrice(input = 0.0, cacheWrite = 0.0, cacheRead = 0.0, output = 0.0)

    private fun roundUp(cents: Double): Long = (ceil(cents / CENTS_STEP - 1e-9) * CENTS_STEP).toLong().coerceAtLeast(CENTS_STEP.toLong())
}
