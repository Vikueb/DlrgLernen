package de.vikueb.dlrglernen.domain.exam

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class ExamSettingsTest {
    @Test
    fun withoutAnythingStoredItIsTwentyQuestionsAndNinetyPercent() {
        assertThat(initialExamSettings(stored = null, deckPassPercent = null, available = 125)).isEqualTo(ExamSettings(20, 90))
    }

    @Test
    fun theDeckFileSeedsThePassMark() {
        assertThat(initialExamSettings(stored = null, deckPassPercent = 70, available = 125)).isEqualTo(ExamSettings(20, 70))
    }

    @Test
    fun theLastValuesOfThisDeckWinOverTheDeckFile() {
        assertThat(initialExamSettings(ExamSettings(45, 80), deckPassPercent = 70, available = 125)).isEqualTo(ExamSettings(45, 80))
    }

    @Test
    fun theCountIsCappedByTheAvailableQuestions() {
        assertThat(initialExamSettings(null, null, available = 12)).isEqualTo(ExamSettings(12, 90))
        assertThat(initialExamSettings(ExamSettings(45, 80), null, available = 30)).isEqualTo(ExamSettings(30, 80))
    }

    @Test
    fun settingsNeedAQuestionAndAPassMarkFromOneToHundred() {
        assertThrows(IllegalArgumentException::class.java) { ExamSettings(0, 90) }
        assertThrows(IllegalArgumentException::class.java) { ExamSettings(20, 0) }
        assertThrows(IllegalArgumentException::class.java) { ExamSettings(20, 101) }
        assertThat(ExamSettings(1, 1)).isEqualTo(ExamSettings(1, 1))
        assertThat(ExamSettings(1, 100).passPercent).isEqualTo(100)
    }

    @Test
    fun aQuestionCountIsDigitsWithinTheAvailableQuestions() {
        assertThat(parseExamQuestions("25", available = 125)).isEqualTo(25)
        assertThat(parseExamQuestions(" 7 ", available = 125)).isEqualTo(7)
        assertThat(parseExamQuestions("125", available = 125)).isEqualTo(125)
        listOf("", "0", "126", "-3", "2.5", "1e2", "zehn", "99999999999").forEach {
            assertThat(parseExamQuestions(it, available = 125)).isNull()
        }
    }

    @Test
    fun aPassMarkIsDigitsFromOneToHundred() {
        assertThat(parsePassPercent("1")).isEqualTo(1)
        assertThat(parsePassPercent("90")).isEqualTo(90)
        assertThat(parsePassPercent("100")).isEqualTo(100)
        listOf("", "0", "101", "-5", "70.5", "70 %", "abc").forEach { assertThat(parsePassPercent(it)).isNull() }
    }
}
