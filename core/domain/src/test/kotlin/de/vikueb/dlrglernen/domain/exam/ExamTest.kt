package de.vikueb.dlrglernen.domain.exam

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.session.StudyItems.multipleChoice
import de.vikueb.dlrglernen.domain.session.StudyItems.questionAnswer
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.random.Random

class ExamTest {
    @Test
    fun offersTheSizesBelowTheAvailableQuestionsPlusAll() {
        assertThat(examSizes(125)).containsExactly(10, 20, 30, 125).inOrder()
        assertThat(examSizes(30)).containsExactly(10, 20, 30).inOrder()
        assertThat(examSizes(25)).containsExactly(10, 20, 25).inOrder()
        assertThat(examSizes(5)).containsExactly(5)
        assertThat(examSizes(0)).isEmpty()
    }

    @Test
    fun theDefaultIsThirtyCappedByTheAvailableQuestions() {
        assertThat(defaultExamSize(125)).isEqualTo(30)
        assertThat(defaultExamSize(12)).isEqualTo(12)
    }

    @Test
    fun samplesDistinctRandomQuestionsReproduciblyForASeed() {
        val cards = (1..50).map { multipleChoice("mc$it").card }
        val first = sampleExam(cards, 10, Random(7))
        assertThat(first).hasSize(10)
        assertThat(first.toSet()).hasSize(10)
        assertThat(cards).containsAtLeastElementsIn(first)
        assertThat(sampleExam(cards, 10, Random(7))).isEqualTo(first)
        assertThat(first).isNotEqualTo(cards.take(10))
    }

    @Test
    fun anExamAsksMultipleChoiceCardsOnly() {
        assertThrows(IllegalArgumentException::class.java) { ExamAnswer(questionAnswer("qa").card, emptySet()) }
    }

    @Test
    fun rejectsAnEmptyExam() {
        assertThrows(IllegalArgumentException::class.java) { sampleExam(listOf(multipleChoice("a").card), 0, Random(1)) }
    }

    @Test
    fun samplesAllQuestionsWhenMoreAreAskedFor() {
        val cards = (1..5).map { multipleChoice("mc$it").card }
        assertThat(sampleExam(cards, 30, Random(1))).containsExactlyElementsIn(cards)
    }

    @Test
    fun countsOnlyExactSelectionsAsCorrect() {
        val single = multipleChoice("s", correct = setOf(1)).card
        val several = multipleChoice("m", correct = setOf(0, 2)).card
        val result =
            scoreExam(
                listOf(
                    ExamAnswer(single, setOf(1)),
                    ExamAnswer(several, setOf(0)),
                    ExamAnswer(multipleChoice("u").card, emptySet()),
                    ExamAnswer(multipleChoice("r", correct = setOf(2)).card, setOf(2)),
                ),
            )

        assertThat(result.correct).isEqualTo(2)
        assertThat(result.total).isEqualTo(4)
        assertThat(result.percent).isEqualTo(50)
        assertThat(result.wrong.map { it.card.id.value }).containsExactly("m", "u").inOrder()
        assertThat(result.wrong.last().answered).isFalse()
    }

    @Test
    fun roundsThePercentageHalfUp() {
        assertThat(ExamResult(correct = 2, total = 3, wrong = emptyList()).percent).isEqualTo(67)
        assertThat(ExamResult(correct = 1, total = 8, wrong = emptyList()).percent).isEqualTo(13)
        assertThat(ExamResult(correct = 0, total = 0, wrong = emptyList()).percent).isEqualTo(0)
    }

    @Test
    fun passesWhenAtLeastThePassPercentIsCorrectComparedExactly() {
        assertThat(ExamResult(correct = 14, total = 20, wrong = emptyList()).passes(70)).isTrue()
        assertThat(ExamResult(correct = 13, total = 20, wrong = emptyList()).passes(70)).isFalse()
        // 139 of 200 is 69.5 %, shown rounded as 70 %, but below the pass mark.
        assertThat(ExamResult(correct = 139, total = 200, wrong = emptyList()).passes(70)).isFalse()
        assertThat(ExamResult(correct = 20, total = 20, wrong = emptyList()).passes(100)).isTrue()
        assertThat(ExamResult(correct = 0, total = 0, wrong = emptyList()).passes(1)).isFalse()
    }
}
