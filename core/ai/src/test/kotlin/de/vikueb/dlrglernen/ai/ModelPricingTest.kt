package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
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
    fun theEuroRangeSpansHalfToOneAndAHalfTimesRoundedUpToTenCents() {
        // 1 MTok output with Sonnet = 10 $ = 9,30 €.
        val estimate = TokenEstimate(1, 0, 0, 0, 1_000_000, 0)
        assertThat(ModelPricing.euroRange(estimate, AiModelChoice.BALANCED)).isEqualTo(EuroRange(470, 1_400))
        assertThat(ModelPricing.euroRange(TokenEstimate(1, 10, 0, 0, 10, 10), AiModelChoice.FAST)).isEqualTo(EuroRange(10, 10))
    }
}
