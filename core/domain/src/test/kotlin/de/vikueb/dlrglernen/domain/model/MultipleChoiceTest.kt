package de.vikueb.dlrglernen.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MultipleChoiceTest {
    private val single = MultipleChoice("F", listOf("a", "b", "c"), setOf(1))
    private val several = MultipleChoice("F", listOf("a", "b", "c"), setOf(0, 2))

    @Test
    fun severalAnswersWhenMoreThanOneOptionIsCorrect() {
        assertThat(single.hasSeveralAnswers).isFalse()
        assertThat(several.hasSeveralAnswers).isTrue()
    }

    @Test
    fun onlyTheExactSelectionIsCorrect() {
        assertThat(several.isAnsweredBy(setOf(0, 2))).isTrue()
        assertThat(several.isAnsweredBy(setOf(0))).isFalse()
        assertThat(several.isAnsweredBy(setOf(0, 1, 2))).isFalse()
        assertThat(single.isAnsweredBy(setOf(1))).isTrue()
        assertThat(single.isAnsweredBy(emptySet())).isFalse()
    }

    @Test
    fun toggleReplacesASingleChoiceAndFlipsOneOfSeveral() {
        assertThat(single.toggle(setOf(0), 1)).containsExactly(1)
        assertThat(single.toggle(setOf(1), 1)).containsExactly(1)
        assertThat(several.toggle(setOf(0), 2)).containsExactly(0, 2)
        assertThat(several.toggle(setOf(0, 2), 0)).containsExactly(2)
    }
}
