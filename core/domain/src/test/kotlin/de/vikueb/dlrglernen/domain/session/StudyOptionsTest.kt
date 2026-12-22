package de.vikueb.dlrglernen.domain.session

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.session.StudyItems.multipleChoice
import de.vikueb.dlrglernen.domain.session.StudyItems.now
import de.vikueb.dlrglernen.domain.session.StudyItems.questionAnswer
import de.vikueb.dlrglernen.domain.session.StudyItems.state
import org.junit.Test

class StudyOptionsTest {
    private val dueQa = questionAnswer("qa1", state(dueInMinutes = -10))
    private val newQa = questionAnswer("qa2")
    private val dueMc = multipleChoice("mc1", state(dueInMinutes = -10))
    private val newMc = multipleChoice("mc2")
    private val laterDue = state(dueInMinutes = 60)
    private val laterMc = multipleChoice("mc3", laterDue)
    private val archivedMc = multipleChoice("mc4", archived = true)

    @Test
    fun multipleChoiceOnlyKeepsTheMultipleChoiceCardsInOrder() {
        assertThat(listOf(dueQa, dueMc, newQa, newMc).multipleChoiceOnly()).containsExactly(dueMc, newMc).inOrder()
    }

    @Test
    fun countsAllCardsAndTheMultipleChoiceCardsSeparately() {
        val options = studyOptions(listOf(dueQa, newQa, dueMc, newMc, laterMc, archivedMc), now)

        assertThat(options.all).isEqualTo(StudyCounts(due = 2, new = 2, nextDue = laterDue.due))
        assertThat(options.multipleChoice).isEqualTo(StudyCounts(due = 1, new = 1, nextDue = laterDue.due))
        assertThat(options.multipleChoiceCards).isEqualTo(3)
        assertThat(options.activeCards).isEqualTo(5)
    }

    @Test
    fun theFilterIsOfferedOnlyForAMixOfCardTypes() {
        assertThat(studyOptions(listOf(dueQa, dueMc), now).offersMultipleChoiceFilter).isTrue()
        assertThat(studyOptions(listOf(dueQa, newQa), now).offersMultipleChoiceFilter).isFalse()
        assertThat(studyOptions(listOf(dueMc, newMc), now).offersMultipleChoiceFilter).isFalse()
    }

    @Test
    fun appliesTheDailyLimitsToBothCounts() {
        val options =
            studyOptions(
                listOf(newQa, newMc, multipleChoice("mc5")),
                now,
                DailyLimits(newCards = 2),
                studiedToday = DailyCounts(newCards = 1),
            )
        assertThat(options.all.new).isEqualTo(1)
        assertThat(options.multipleChoice.new).isEqualTo(1)
    }
}
