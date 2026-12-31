package de.vikueb.dlrglernen.domain.settings

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AnswerInputTest {
    @Test
    fun everyChoiceLeavesAWayToAnswer() {
        AnswerInput.entries.forEach { assertThat(it.swipe || it.buttons).isTrue() }
        assertThat(AnswerInput.DEFAULT).isEqualTo(AnswerInput.BOTH)
    }

    @Test
    fun readsTheStoredNameAndTreatsAnythingElseAsNotChosen() {
        assertThat(AnswerInput.fromStored("SWIPE")).isEqualTo(AnswerInput.SWIPE)
        assertThat(AnswerInput.fromStored(null)).isNull()
        assertThat(AnswerInput.fromStored("SHAKE")).isNull()
    }
}
