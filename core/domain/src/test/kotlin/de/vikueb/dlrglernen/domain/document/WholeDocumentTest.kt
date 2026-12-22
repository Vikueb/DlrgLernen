package de.vikueb.dlrglernen.domain.document

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.generation.CHARS_PER_TOKEN
import de.vikueb.dlrglernen.domain.generation.textTokens
import org.junit.Test

class WholeDocumentTest {
    @Test
    fun theSanAHandbookFitsAndALargeDeckDoesNot() {
        assertThat(WholeDocument.fits(166_030)).isTrue()
        assertThat(WholeDocument.fits(WholeDocument.MAX_TOKENS * 5 / 2)).isTrue()
        assertThat(WholeDocument.fits(WholeDocument.MAX_TOKENS * 5 / 2 + 1)).isFalse()
        assertThat(WholeDocument.fits(DocumentLimits().maxDeckChars.toLong())).isFalse()
    }

    @Test
    fun tokensAreCountedLikeTheGenerationEstimateAtTwoAndAHalfCharactersEach() {
        assertThat(CHARS_PER_TOKEN).isEqualTo(2.5)
        assertThat(WholeDocument.tokens(5)).isEqualTo(2)
        assertThat(WholeDocument.tokens(6)).isEqualTo(3)
        assertThat(WholeDocument.tokens(166_030)).isEqualTo(textTokens(166_030))
    }

    @Test
    fun theLimitLeavesRoomForAnswerHistoryAndPromptInAMillionTokens() {
        assertThat(WholeDocument.MAX_TOKENS).isEqualTo(1_000_000L - 8_192 - 10_000 - 3_000)
    }

    @Test
    fun theFirstQuestionWritesTheCacheAndFollowUpsReadIt() {
        val first = WholeDocument.estimate(chars = 300_000, cached = true, followUp = false)
        assertThat(first.cacheWriteTokens).isEqualTo(123_000)
        assertThat(first.inputTokens).isEqualTo(0)
        assertThat(first.outputTokens).isEqualTo(WholeDocument.ANSWER_TOKENS)
        assertThat(first.largestPromptTokens).isEqualTo(123_000)

        val next = WholeDocument.estimate(chars = 300_000, cached = true, followUp = true)
        assertThat(next.cacheReadTokens).isEqualTo(123_000)
        assertThat(next.cacheWriteTokens).isEqualTo(0)
        assertThat(next.inputTokens).isEqualTo(WholeDocument.QUESTION_TOKENS)
    }

    @Test
    fun withoutAPromptCacheEveryQuestionSendsTheWholeDocument() {
        val first = WholeDocument.estimate(chars = 300_000, cached = false, followUp = false)
        val next = WholeDocument.estimate(chars = 300_000, cached = false, followUp = true)

        assertThat(first).isEqualTo(next)
        assertThat(first.inputTokens).isEqualTo(123_000 + WholeDocument.QUESTION_TOKENS)
        assertThat(first.cacheWriteTokens + first.cacheReadTokens).isEqualTo(0)
    }

    @Test
    fun anAnswerWithTheWholeDocumentRecordsEachDocumentOnce() {
        val passages =
            listOf(
                SourcePassage(1, 1, "San A", 0, 0, "1", "a"),
                SourcePassage(2, 1, "San A", 1, 1, "2", "b"),
                SourcePassage(3, 2, "Notizen", 0, null, null, "c"),
            )

        assertThat(WholeDocument.refs(passages))
            .containsExactly(PassageRef(1, WholeDocument.CITATION, "San A"), PassageRef(3, WholeDocument.CITATION, "Notizen"))
            .inOrder()
    }
}
