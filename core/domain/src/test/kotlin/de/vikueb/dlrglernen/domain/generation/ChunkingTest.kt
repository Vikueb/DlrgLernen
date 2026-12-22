package de.vikueb.dlrglernen.domain.generation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ChunkingTest {
    @Test
    fun pdfPagesAreSplitIntoRangesOfTwenty() {
        assertThat(pdfChunks(82)).containsExactly(1..20, 21..40, 41..60, 61..80, 81..82).inOrder()
        assertThat(pdfChunks(20)).containsExactly(1..20)
        assertThat(pdfChunks(1)).containsExactly(1..1)
        assertThat(pdfChunks(0)).isEmpty()
    }

    @Test
    fun shortTextIsOneChunk() {
        assertThat(chunkText("Kurzer Text.", maxChars = 100)).containsExactly("Kurzer Text.")
    }

    @Test
    fun textIsSplitBeforeAHeadingInTheSecondHalf() {
        val first = "Einleitung. " + "a".repeat(60) + "\n\n" + "b".repeat(10) + "\n"
        val second = "# Kapitel 2\n" + "c".repeat(30)
        val chunks = chunkText(first + second, maxChars = 100)
        assertThat(chunks).containsExactly(first, second).inOrder()
    }

    @Test
    fun withoutAHeadingTextIsSplitAtABlankLineThenAtASentenceEnd() {
        val paragraphs = "a".repeat(70) + "\n\n" + "b".repeat(50)
        assertThat(chunkText(paragraphs, maxChars = 100)).containsExactly("a".repeat(70) + "\n\n", "b".repeat(50)).inOrder()

        val sentences = "a".repeat(70) + ". " + "b".repeat(50)
        assertThat(chunkText(sentences, maxChars = 100)).containsExactly("a".repeat(70) + ". ", "b".repeat(50)).inOrder()
    }

    @Test
    fun aHardCutNeverSplitsASurrogatePair() {
        val text = "a".repeat(99) + "😀" + "b".repeat(10)
        val chunks = checkNotNull(chunkText(text, maxChars = 100))
        assertThat(chunks.joinToString("")).isEqualTo(text)
        chunks.forEach { chunk ->
            assertThat(chunk.length).isAtMost(100)
            assertThat(chunk.last().isHighSurrogate()).isFalse()
            assertThat(chunk.first().isLowSurrogate()).isFalse()
        }
    }

    @Test
    fun everyChunkKeepsTheLimitAndNothingIsLost() {
        val text = (1..50).joinToString("\n\n") { "# Teil $it\n" + "Satz. ".repeat(it % 7 + 1) }
        val chunks = checkNotNull(chunkText(text, maxChars = 120))
        assertThat(chunks.joinToString("")).isEqualTo(text)
        assertThat(chunks.all { it.length <= 120 }).isTrue()
    }

    @Test
    fun tooManyChunksIsRejected() {
        assertThat(chunkText("a".repeat(3_000), maxChars = 100)).hasSize(30)
        assertThat(chunkText("a".repeat(3_001), maxChars = 100)).isNull()
    }

    @Test
    fun megabytesOfTextAreSplitInLinearTime() {
        val text = "Wort ".repeat(1 shl 20) // 5 MiB, only whitespace to split at
        chunkText(text, 1_200, Int.MAX_VALUE) // warm-up

        val started = System.nanoTime()
        val chunks = checkNotNull(chunkText(text, 1_200, Int.MAX_VALUE))
        val millis = (System.nanoTime() - started) / 1_000_000

        assertThat(chunks.joinToString("")).isEqualTo(text)
        assertThat(chunks.all { it.length <= 1_200 }).isTrue()
        assertThat(millis).isLessThan(500)
    }
}
