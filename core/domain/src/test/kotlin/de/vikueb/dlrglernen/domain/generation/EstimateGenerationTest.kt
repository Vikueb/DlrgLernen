package de.vikueb.dlrglernen.domain.generation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class EstimateGenerationTest {
    @Test
    fun aPdfIsWrittenToTheCacheOnceAndReadFromItByEveryFurtherChunk() {
        val estimate = estimateGeneration(SourceSize.Pdf(pages = 82))
        val document = 82 * 4_500L
        assertThat(estimate.chunks).isEqualTo(5)
        assertThat(estimate.cacheWriteTokens).isEqualTo(document)
        assertThat(estimate.cacheReadTokens).isEqualTo(4 * document)
        assertThat(estimate.inputTokens).isEqualTo(5 * PROMPT_TOKENS)
        assertThat(estimate.outputTokens).isEqualTo(82 * 1_200L)
        assertThat(estimate.largestPromptTokens).isEqualTo(document + PROMPT_TOKENS)
    }

    @Test
    fun aProviderCountingPdfPagesDifferentlyPassesItsOwnPageTokens() {
        val estimate = estimateGeneration(SourceSize.Pdf(pages = 82), pdfPageTokens = 560)
        assertThat(estimate.cacheWriteTokens).isEqualTo(82 * 560L)
        assertThat(estimate.cacheReadTokens).isEqualTo(4 * 82 * 560L)
        assertThat(estimate.outputTokens).isEqualTo(82 * 1_200L)
    }

    @Test
    fun textIsSentOnceChunkByChunk() {
        val estimate = estimateGeneration(SourceSize.Text(chars = 90_000, chunks = 3))
        assertThat(estimate.chunks).isEqualTo(3)
        assertThat(estimate.cacheWriteTokens).isEqualTo(0)
        assertThat(estimate.cacheReadTokens).isEqualTo(0)
        assertThat(estimate.inputTokens).isEqualTo(36_000L + 3 * PROMPT_TOKENS)
        assertThat(estimate.outputTokens).isEqualTo(30 * 1_200L)
        assertThat(estimate.largestPromptTokens).isEqualTo(16_000L + PROMPT_TOKENS)
    }

    @Test
    fun theChunkCountComesFromTheActualSplitAndAShortTextStillCostsOutput() {
        val text = "Absatz.\n\n".repeat(9_000)
        val chunks = chunkText(text)!!.size
        val estimate = estimateGeneration(SourceSize.Text(text.length, chunks))
        assertThat(estimate.chunks).isEqualTo(chunks)
        assertThat(estimate.inputTokens).isEqualTo(text.length * 2L / 5 + chunks * PROMPT_TOKENS)

        assertThat(estimateGeneration(SourceSize.Text(chars = 100, chunks = 1)).outputTokens).isEqualTo(1_200L)
    }
}
