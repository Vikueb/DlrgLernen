package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.document.WholeDocument
import de.vikueb.dlrglernen.domain.generation.SourceSize
import de.vikueb.dlrglernen.domain.generation.TokenEstimate
import de.vikueb.dlrglernen.domain.generation.estimateGeneration
import org.junit.Test

class ModelPricingTest {
    private val sanA = estimateGeneration(SourceSize.Pdf(pages = 82))

    @Test
    fun theSanAScriptCostsOneToThreeDollarsWithSonnet() {
        assertThat(ModelPricing.usd(sanA, AiModelChoice.BALANCED)).isIn(
            com.google.common.collect.Range
                .closed(1.0, 3.0),
        )
    }

    @Test
    fun opusCostsTwiceAsMuchAndLongHaikuPromptsCostMore() {
        assertThat(ModelPricing.usd(sanA, AiModelChoice.THOROUGH)).isWithin(1e-9).of(2 * ModelPricing.usd(sanA, AiModelChoice.BALANCED))
        val short = TokenEstimate(1, 1_000_000, 0, 0, 0, largestPromptTokens = 100_000)
        assertThat(ModelPricing.usd(short, AiModelChoice.FAST)).isWithin(1e-9).of(0.1)
        assertThat(ModelPricing.usd(short.copy(largestPromptTokens = 100_001), AiModelChoice.FAST)).isWithin(1e-9).of(0.5)
    }

    @Test
    fun theDocumentIsWrittenAtTheOneHourPriceAndReadAtTheCachePrice() {
        // Docs "Pricing": 1h cache writes are twice the base input price.
        val writes = TokenEstimate(1, 0, 1_000_000, 0, 0, 0)
        assertThat(ModelPricing.usd(writes, AiModelChoice.BALANCED)).isWithin(1e-9).of(4.0)
        assertThat(ModelPricing.usd(writes, AiModelChoice.THOROUGH)).isWithin(1e-9).of(8.0)
        assertThat(ModelPricing.usd(writes, AiModelChoice.FAST)).isWithin(1e-9).of(0.2)
        assertThat(ModelPricing.usd(writes.copy(largestPromptTokens = 200_000), AiModelChoice.FAST)).isWithin(1e-9).of(1.0)
        val reads = TokenEstimate(1, 0, 0, 1_000_000, 0, 0)
        assertThat(ModelPricing.usd(reads, AiModelChoice.BALANCED)).isWithin(1e-9).of(0.1)
    }

    @Test
    fun theEuroRangeSpansHalfToOneAndAHalfTimesRoundedUpToTenCents() {
        // 1 MTok output with Sonnet = 10 $ = 9,30 €.
        val estimate = TokenEstimate(1, 0, 0, 0, 1_000_000, 0)
        assertThat(ModelPricing.euroRange(estimate, AiModelChoice.BALANCED)).isEqualTo(EuroRange(470, 1_400))
        assertThat(ModelPricing.euroRange(TokenEstimate(1, 10, 0, 0, 10, 10), AiModelChoice.FAST)).isEqualTo(EuroRange(10, 10))
    }

    @Test
    fun geminiHasItsOwnPricesWithTheCacheWriteSurchargeOfGemini4() {
        val million = TokenEstimate(1, 1_000_000, 1_000_000, 1_000_000, 1_000_000, 0)

        fun gemini(model: AiModelChoice) = ModelPricing.usd(million, AiSelection(AiProvider.GEMINI, model))

        // aistudio.google.com/docs/pricing, paid tier: input, cache write (1.25× on Gemini 4 from 2027-01-12, none on
        // Flash-Lite), cache read, output.
        assertThat(gemini(AiModelChoice.FAST)).isWithin(1e-9).of(0.30 + 0.30 + 0.03 + 2.50)
        assertThat(gemini(AiModelChoice.BALANCED)).isWithin(1e-9).of(1.50 + 1.875 + 0.075 + 7.50)
        assertThat(gemini(AiModelChoice.THOROUGH)).isWithin(1e-9).of(3.00 + 3.75 + 0.15 + 15.00)
        assertThat(ModelPricing.usd(million, AiSelection(AiProvider.ANTHROPIC, AiModelChoice.BALANCED)))
            .isWithin(1e-9)
            .of(ModelPricing.usd(million, AiModelChoice.BALANCED))
    }

    @Test
    fun askingWithTheWholeSanAHandbookCostsCentsWithSonnetAndLessAfterwards() {
        val sonnet = AiSelection(AiProvider.ANTHROPIC, AiModelChoice.BALANCED)
        val first = ModelPricing.euroRange(WholeDocument.estimate(166_030, cached = true, followUp = false), sonnet)
        val next = ModelPricing.euroRange(WholeDocument.estimate(166_030, cached = true, followUp = true), sonnet)

        assertThat(first).isEqualTo(EuroRange(20, 50))
        assertThat(next).isEqualTo(EuroRange(10, 10))
    }

    @Test
    fun generatingFromAPdfWithGeminiCountsItsOwnPageTokensAndPrices() {
        val helium = AiSelection(AiProvider.GEMINI, AiModelChoice.BALANCED)
        val pages = SourceSize.Pdf(pages = 82)
        val estimate = estimateGeneration(pages, pdfPageTokens = 560)

        assertThat(ModelPricing.pdfPageTokens(AiProvider.GEMINI)).isEqualTo(560L)
        assertThat(ModelPricing.pdfPageTokens(AiProvider.ANTHROPIC)).isEqualTo(4_500L)
        // Their figures are documented: one number for both ends.
        assertThat(ModelPricing.pdfPageTokenRange(AiProvider.GEMINI)).isEqualTo(560L..560L)
        assertThat(ModelPricing.pdfPageTokenRange(AiProvider.ANTHROPIC)).isEqualTo(4_500L..4_500L)
        assertThat(ModelPricing.generationRange(pages, helium)).isEqualTo(ModelPricing.euroRange(estimate, helium))
        // Mostly the cards (output): below one dollar for the San A handbook.
        assertThat(ModelPricing.usd(estimate, helium)).isIn(
            com.google.common.collect.Range
                .closed(0.5, 1.0),
        )
        val sonnet = AiSelection(AiProvider.ANTHROPIC, AiModelChoice.BALANCED)
        assertThat(ModelPricing.generationRange(pages, sonnet)).isEqualTo(ModelPricing.euroRange(sanA, sonnet))
    }

    @Test
    fun withGeminiTheUpperEndAssumesThatEveryChunkMissesTheImplicitCache() {
        val helium = AiSelection(AiProvider.GEMINI, AiModelChoice.BALANCED)
        // 150 pages, 8 chunks: expected 1.59 $ with cache hits; every chunk missing (writing the document again at
        // 1.25× input) 2.65 $, and the upper end keeps its 1.5× margin on that: 3.97 $ = 3.69 €.
        assertThat(ModelPricing.generationRange(SourceSize.Pdf(150), helium)).isEqualTo(EuroRange(80, 370))
        assertThat(ModelPricing.generationRange(SourceSize.Pdf(80), helium)).isEqualTo(EuroRange(40, 150))
        // One chunk reads nothing from the cache: nothing changes.
        assertThat(ModelPricing.generationRange(SourceSize.Pdf(20), helium)).isEqualTo(EuroRange(10, 30))
        // Anthropic's cache is guaranteed for its TTL: the upper end stays 1.5× the expected cost.
        val sonnet = AiSelection(AiProvider.ANTHROPIC, AiModelChoice.BALANCED)
        val cents = ModelPricing.usd(sanA, sonnet) * ModelPricing.USD_TO_EUR * 100
        assertThat(ModelPricing.euroRange(sanA, sonnet).maxCents).isEqualTo((kotlin.math.ceil(cents * 1.5 / 10 - 1e-9) * 10).toLong())
    }

    @Test
    fun openAiHasItsOwnPricesWithLongContextRatesAbove272kPromptTokens() {
        fun million(promptTokens: Long) = TokenEstimate(1, 1_000_000, 1_000_000, 1_000_000, 1_000_000, promptTokens)

        fun openAi(
            model: AiModelChoice,
            promptTokens: Long = 272_000,
        ) = ModelPricing.usd(million(promptTokens), AiSelection(AiProvider.OPENAI, model))

        // developers.openai.com/api/docs/pricing: input, 30-minute cache write, cache read, output.
        assertThat(openAi(AiModelChoice.FAST)).isWithin(1e-9).of(0.10 + 0.125 + 0.01 + 0.50)
        assertThat(openAi(AiModelChoice.BALANCED)).isWithin(1e-9).of(2.00 + 2.50 + 0.10 + 10.00)
        assertThat(openAi(AiModelChoice.THOROUGH)).isWithin(1e-9).of(8.00 + 10.00 + 0.40 + 40.00)
        assertThat(openAi(AiModelChoice.FAST, 272_001)).isWithin(1e-9).of(0.20 + 0.25 + 0.02 + 0.75)
        assertThat(openAi(AiModelChoice.BALANCED, 272_001)).isWithin(1e-9).of(4.00 + 5.00 + 0.20 + 15.00)
        assertThat(openAi(AiModelChoice.THOROUGH, 272_001)).isWithin(1e-9).of(16.00 + 20.00 + 0.80 + 60.00)
    }

    @Test
    fun generatingFromAPdfWithOpenAiCountsTextAndPageImage() {
        val sol = AiSelection(AiProvider.OPENAI, AiModelChoice.BALANCED)
        assertThat(ModelPricing.pdfPageTokens(AiProvider.OPENAI)).isEqualTo(4_000L)

        // 40 pages, 2 chunks: the document (160 000 tokens) written once at 2.50 $, read once at 0.10 $, two
        // instructions at 2 $ and 48 000 output tokens at 10 $ per MTok: 0.908 $. Without cache hits 1.292 $.
        val forty = estimateGeneration(SourceSize.Pdf(40), pdfPageTokens = 4_000)
        assertThat(ModelPricing.usd(forty, sol)).isWithin(1e-9).of(0.908)
        // How many tokens a page costs is not documented: 4 000 is the upper end only. The lower end takes 1 400
        // (the page image at 72 dpi plus its text): 0.6376 $, half of it rounded up to 0.30 €.
        assertThat(ModelPricing.pdfPageTokenRange(AiProvider.OPENAI)).isEqualTo(1_400L..4_000L)
        val fortyLow = estimateGeneration(SourceSize.Pdf(40), pdfPageTokens = 1_400)
        assertThat(ModelPricing.usd(fortyLow, sol)).isWithin(1e-9).of(0.6376)
        assertThat(ModelPricing.generationRange(SourceSize.Pdf(40), sol)).isEqualTo(EuroRange(30, 190))
        // 100 pages cross the long-context rates at the upper end only: a wide range, disproportionately expensive.
        assertThat(ModelPricing.generationRange(SourceSize.Pdf(100), sol)).isEqualTo(EuroRange(80, 1660))

        // 100 pages: 400 000 prompt tokens, every token at the long-context rates.
        val hundred = estimateGeneration(SourceSize.Pdf(100), pdfPageTokens = 4_000)
        assertThat(ModelPricing.usd(hundred, sol)).isWithin(1e-9).of(4.18)
    }

    @Test
    fun aResumedRunCostsOnlyItsRemainingChunks() {
        val helium = AiSelection(AiProvider.GEMINI, AiModelChoice.BALANCED)
        val whole = ModelPricing.generationRange(SourceSize.Pdf(150), helium)
        val rest = ModelPricing.generationRange(SourceSize.Pdf(150), helium, fromChunk = 6)
        assertThat(rest).isEqualTo(ModelPricing.euroRange(estimateGeneration(SourceSize.Pdf(150), 560, fromChunk = 6), helium))
        assertThat(rest.maxCents).isLessThan(whole.maxCents)
    }
}
