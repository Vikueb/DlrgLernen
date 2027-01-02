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
        val single = MultipleChoice("F", listOf("a", "b"), setOf(0))
        val several = MultipleChoice("F", listOf("a", "b"), setOf(0, 1))
        assertThat(Choosing(setOf(0)).toggle(1, single)).isEqualTo(Choosing(setOf(1)))
        assertThat(Choosing(setOf(0)).toggle(1, several)).isEqualTo(Choosing(setOf(0, 1)))
        assertThat(Choosing(setOf(0, 1)).toggle(0, several)).isEqualTo(Choosing(setOf(1)))
        assertThat(Checked(setOf(0)).toggle(1, several)).isEqualTo(Checked(setOf(0)))
        assertThat(Question.toggle(1, QuestionAnswer("F", "A"))).isEqualTo(Question)
    }

    @Test
    fun onlyATurnedQuestionCardTurnsBackAMultipleChoiceCheckStays() {
        assertThat(Answer.hide()).isEqualTo(Question)
        assertThat(Question.hide()).isEqualTo(Question)
        assertThat(Checked(setOf(1)).hide()).isEqualTo(Checked(setOf(1)))
        assertThat(Choosing(setOf(1)).hide()).isEqualTo(Choosing(setOf(1)))
        assertThat(listOf(Question, Answer, Choosing(), Checked(emptySet())).map { it.canHide })
            .containsExactly(false, true, false, false)
            .inOrder()
    }
}
