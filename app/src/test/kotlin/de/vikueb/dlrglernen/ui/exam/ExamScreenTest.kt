package de.vikueb.dlrglernen.ui.exam

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.exam.ExamAnswer
import de.vikueb.dlrglernen.domain.exam.scoreExam
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.exam.ExamUiState.Answering
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExamScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val single =
        card("single", MultipleChoice("Notruf?", listOf("110", "112", "19222"), setOf(1), explanation = "112 ist europaweit."))
            .copy(contentFlags = listOf(ContentFlag(ContentFlag.Severity.WARNING, "Neue Leitlinie.", Provenance.AI)))
    private val several = card("several", MultipleChoice("Welche?", listOf("A", "B", "C"), setOf(0, 2)))
    private val answering = Answering("San A", ExamAnswer(single, emptySet()), index = 0, total = 3, unanswered = 3)

    private val actions = RecordingExamActions()
    private var backs = 0
    private val practised = mutableListOf<List<CardId>>()

    private fun show(
        state: ExamUiState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) { ExamScreen(state, actions, onBack = { backs++ }, onPracticeWrong = { practised += it }) }

    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun aQuestionIsAnsweredWithoutFeedback() {
        show(answering.copy(question = ExamAnswer(single, setOf(0))))
        compose.onNodeWithText("Prüfung").assertIsDisplayed()
        compose.onNodeWithText("Frage 1 von 3").assertIsDisplayed()
        compose.onNodeWithText("Notruf?").assertIsDisplayed()
        compose.onNodeWithText("Nicht ganz richtig").assertDoesNotExist()
        compose.onNodeWithText("Bestehensgrenze", substring = true).assertDoesNotExist()
        compose.onNodeWithText("bestanden", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("112 ist europaweit.").assertDoesNotExist()
        compose.onNodeWithText("Vorherige Frage").assertIsNotEnabled()

        compose.onNodeWithText("112").performClick()
        compose.onNodeWithText("Weiter").performClick()
        assertThat(actions.calls).containsExactly("toggle 1", "next").inOrder()
    }

    @Test
    fun severalAnswersStateTheExactRule() {
        show(answering.copy(question = ExamAnswer(several, emptySet()), index = 1))
        compose
            .onNodeWithText("Mehrere Antworten sind richtig. Es zählt nur, wenn genau die richtigen gewählt sind.")
            .assertIsDisplayed()
        compose.onNodeWithText("Vorherige Frage").performClick()
        assertThat(actions.calls).containsExactly("previous")
    }

    @Test
    fun theExamCanBeSubmittedFromAnyQuestion() {
        show(answering.copy(unanswered = 1))
        compose.onNodeWithText("Abgeben").performClick()
        compose.onNodeWithText("1 Frage ist unbeantwortet und zählt als falsch.").assertIsDisplayed()
        compose.onAllNodesWithText("Abgeben").onLast().performClick()
        assertThat(actions.calls).containsExactly("submit")
    }

    @Test
    fun theLastQuestionSubmitsAfterAskingAndNamesTheUnanswered() {
        show(answering.copy(question = ExamAnswer(single, setOf(1)), index = 2, unanswered = 2), fontScale = 2f)
        compose.onNodeWithText("Abgeben").performClick()
        compose.onNodeWithText("Prüfung abgeben?").assertIsDisplayed()
        compose.onNodeWithText("2 Fragen sind unbeantwortet und zählen als falsch.").assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.onNodeWithText("Prüfung abgeben?").assertDoesNotExist()
        compose.onNodeWithText("112").assertIsSelected()
        assertThat(actions.calls).isEmpty()

        compose.onNodeWithText("Abgeben").performClick()
        compose.onAllNodesWithText("Abgeben").onLast().performClick()
        assertThat(actions.calls).containsExactly("submit")
    }

    @Test
    fun leavingAnExamInProgressAsksFirst() {
        show(answering)
        pressBack()
        compose.onNodeWithText("Prüfung abbrechen?").assertIsDisplayed()
        compose.onNodeWithText("Weiter prüfen").performClick()
        assertThat(backs).isEqualTo(0)

        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Deine Antworten gehen verloren.").assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").assertDoesNotExist()
        compose.onNodeWithText("Prüfung beenden").performClick()
        assertThat(backs).isEqualTo(1)
    }

    @Test
    fun theResultListsTheWrongAnswersWithTheirSolutionAndFlags() {
        val result =
            scoreExam(
                listOf(ExamAnswer(single, setOf(0)), ExamAnswer(several, emptySet()), ExamAnswer(card("ok", single.content), setOf(1))),
            )
        show(ExamUiState.Result("San A", result, passPercent = 90))
        compose.onNodeWithText("Nicht bestanden").assertIsFocused()
        compose
            .onNodeWithText("1 von 3 richtig (33 %)")
            .assertIsDisplayed()
            .assert(isHeading())
        compose.onNodeWithText("Nicht ganz richtig").assertDoesNotExist()
        compose.onNodeWithText("Notruf?").assert(isHeading())
        compose.onNodeWithText("Zählt nicht für den Lernplan.").assertIsDisplayed()
        compose.onNodeWithText("112 ist europaweit.").assertIsDisplayed()
        compose.onNodeWithText("Neue Leitlinie.").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Nicht beantwortet"))
        compose.onNodeWithText("Nicht beantwortet").assertIsDisplayed()

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Falsche Antworten üben (2)"))
        compose.onNodeWithText("Falsche Antworten üben (2)").performClick()
        assertThat(practised).containsExactly(listOf(single.id, several.id))
    }

    @Test
    fun aResultWithAPassMarkSaysPassedFirstAndNamesTheMark() {
        val result =
            scoreExam(
                listOf(ExamAnswer(single, setOf(1)), ExamAnswer(several, setOf(0, 2)), ExamAnswer(card("x", single.content), setOf(0))),
            )
        show(ExamUiState.Result("San A", result, passPercent = 60))
        compose
            .onNodeWithText("Bestanden")
            .assertIsDisplayed()
            .assertIsFocused()
            .assert(isHeading())
        compose.onNodeWithText("Bestehensgrenze: 60 %").assertIsDisplayed()
        compose.onNodeWithText("2 von 3 richtig (67 %)").assertIsDisplayed()
        compose.onNodeWithText("Nicht bestanden").assertDoesNotExist()
    }

    @Test
    fun aResultBelowThePassMarkSaysNotPassed() {
        val result =
            scoreExam(listOf(ExamAnswer(single, setOf(1)), ExamAnswer(several, setOf(0)), ExamAnswer(card("x", single.content), setOf(0))))
        show(ExamUiState.Result("San A", result, passPercent = 70), fontScale = 2f)
        compose.onNodeWithText("Nicht bestanden").assertIsDisplayed().assertIsFocused()
        compose.onNodeWithText("Bestehensgrenze: 70 %").assertIsDisplayed()
        compose.onNodeWithText("Bestanden").assertDoesNotExist()
    }

    @Test
    fun aPerfectResultHasNothingToPractise() {
        show(ExamUiState.Result("San A", scoreExam(listOf(ExamAnswer(single, setOf(1)))), passPercent = 90))
        compose.onNodeWithText("1 von 1 richtig (100 %)").assertIsDisplayed()
        compose.onNodeWithText("Alles richtig beantwortet.").assertIsDisplayed()
        compose.onNodeWithText("Falsche Antworten üben", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Zurück zur Übersicht").performClick()
        pressBack()
        assertThat(backs).isEqualTo(1)
    }

    @Test
    fun anExamWhoseCardsWereDeletedSaysSo() {
        show(ExamUiState.Gone)
        compose.onNodeWithText("Die Fragen dieser Prüfung gibt es nicht mehr.").assertIsDisplayed()
    }

    @Test
    fun aDeckWithoutMultipleChoiceSaysSo() {
        show(ExamUiState.NoQuestions)
        compose.onNodeWithText("Dieses Deck hat keine Multiple-Choice-Fragen.").assertIsDisplayed()
        compose.onNodeWithText("Zurück").performClick()
        assertThat(backs).isEqualTo(1)
    }

    private class RecordingExamActions : ExamActions {
        val calls = mutableListOf<String>()

        override fun toggle(option: Int) {
            calls += "toggle $option"
        }

        override fun previous() {
            calls += "previous"
        }

        override fun next() {
            calls += "next"
        }

        override fun submit() {
            calls += "submit"
        }
    }
}
