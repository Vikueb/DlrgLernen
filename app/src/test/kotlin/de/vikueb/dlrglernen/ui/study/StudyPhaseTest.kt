package de.vikueb.dlrglernen.ui.study

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.ui.study.StudyPhase.Answer
import de.vikueb.dlrglernen.ui.study.StudyPhase.Checked
import de.vikueb.dlrglernen.ui.study.StudyPhase.Choosing
import de.vikueb.dlrglernen.ui.study.StudyPhase.Question
import org.junit.Test

class StudyPhaseTest {
    @Test
    fun startsWithTheQuestionOrAnEmptyChoice() {
        assertThat(StudyPhase.start(QuestionAnswer("F", "A"))).isEqualTo(Question)
        assertThat(StudyPhase.start(MultipleChoice("F", listOf("a", "b"), setOf(0)))).isEqualTo(Choosing())
    }

    @Test
    fun revealTurnsTheCardOrChecksANonEmptySelection() {
        assertThat(Question.reveal()).isEqualTo(Answer)
        assertThat(Answer.reveal()).isEqualTo(Answer)
        assertThat(Choosing().reveal()).isEqualTo(Choosing())
        assertThat(Choosing(setOf(1)).reveal()).isEqualTo(Checked(setOf(1)))
        assertThat(Checked(setOf(1)).reveal()).isEqualTo(Checked(setOf(1)))
        assertThat(listOf(Question, Answer, Choosing(), Checked(emptySet())).map { it.revealed })
            .containsExactly(false, true, false, true)
            .inOrder()
    }

    @Test
    fun singleChoiceReplacesMultipleChoiceTogglesAndCheckedIsLocked() {
        assertThat(Choosing(setOf(0)).toggle(1, multiple = false)).isEqualTo(Choosing(setOf(1)))
        assertThat(Choosing(setOf(0)).toggle(1, multiple = true)).isEqualTo(Choosing(setOf(0, 1)))
        assertThat(Choosing(setOf(0, 1)).toggle(0, multiple = true)).isEqualTo(Choosing(setOf(1)))
        assertThat(Checked(setOf(0)).toggle(1, multiple = true)).isEqualTo(Checked(setOf(0)))
        assertThat(Question.toggle(1, multiple = false)).isEqualTo(Question)
    }

    @Test
    fun severalAnswersWhenMoreThanOneOptionIsCorrect() {
        assertThat(MultipleChoice("F", listOf("a", "b"), setOf(0)).hasSeveralAnswers).isFalse()
        assertThat(MultipleChoice("F", listOf("a", "b"), setOf(0, 1)).hasSeveralAnswers).isTrue()
    }
}
