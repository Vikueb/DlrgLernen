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
 * write (2× input) the generation uses, for Gemini the write of its implicit cache.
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
 * Local cost estimates in euros (card generation, questions with the whole document). Both providers bill in US dollars; the prices and the exchange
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

    /**
     * Tokens of one PDF page in a request: Claude's upper end (text plus page image), or Gemini 3/4 at the default
     * `medium` resolution, "about … 560" (aistudio.google.com/docs/document-processing).
     */
    fun pdfPageTokens(provider: AiProvider): Long =
        when (provider) {
            AiProvider.ANTHROPIC -> TOKENS_PER_PDF_PAGE
            AiProvider.GEMINI -> GEMINI_TOKENS_PER_PDF_PAGE
        }

    private const val GEMINI_TOKENS_PER_PDF_PAGE = 560L

    /** The range for generating cards from a document of [size] with [selection]. */
    fun generationRange(
        size: SourceSize,
        selection: AiSelection,
    ): EuroRange = euroRange(estimateGeneration(size, pdfPageTokens(selection.provider)), selection)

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
     * retention window or cost savings", aistudio.google.com/docs/caching): its upper end assumes that every request
     * misses it and writes the document again.
     */
    fun euroRange(
        estimate: TokenEstimate,
        selection: AiSelection,
    ): EuroRange {
        val worst =
            when (selection.provider) {
                AiProvider.ANTHROPIC -> estimate
                AiProvider.GEMINI -> estimate.withoutCacheHits()
            }
        return EuroRange(roundUp(cents(estimate, selection) * LOW), roundUp(cents(worst, selection) * HIGH))
    }

    private fun cents(
        estimate: TokenEstimate,
        selection: AiSelection,
    ) = usd(estimate, selection) * USD_TO_EUR * 100

    /** Every cache read missed: the tokens are written to the cache again instead. */
    private fun TokenEstimate.withoutCacheHits() = copy(cacheWriteTokens = cacheWriteTokens + cacheReadTokens, cacheReadTokens = 0)

    private fun roundUp(cents: Double): Long = (ceil(cents / CENTS_STEP - 1e-9) * CENTS_STEP).toLong().coerceAtLeast(CENTS_STEP.toLong())
}
