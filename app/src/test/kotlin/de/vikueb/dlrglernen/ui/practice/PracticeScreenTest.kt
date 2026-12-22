package de.vikueb.dlrglernen.ui.practice

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.practice.PracticeUiState.Practicing
import de.vikueb.dlrglernen.ui.practice.PracticeUiState.RoundFinished
import de.vikueb.dlrglernen.ui.setThemed
import de.vikueb.dlrglernen.ui.study.StudyPhase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PracticeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val qa = Practicing("San A", card("qa"), StudyPhase.Question, position = 3, roundSize = 20)
    private val mc = card("mc", MultipleChoice("Notruf?", listOf("110", "112"), setOf(1)))
    private val actions = RecordingPracticeActions()
    private var backs = 0
    private val chats = mutableListOf<String>()

    private fun show(
        state: PracticeUiState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) { PracticeScreen(state, actions, onBack = { backs++ }, onOpenChat = { chats += it.value }) }

    @Test
    fun showsThatPracticeDoesNotCountAndTheRoundProgress() {
        show(qa)
        compose.onNodeWithText("Übungsmodus – zählt nicht für den Lernplan").assertIsDisplayed()
        compose.onNodeWithText("Karte 3 von 20").assertIsDisplayed()
        compose.onNodeWithText("Frage qa").assertIsDisplayed()
        compose.onNodeWithText("Gewusst").assertDoesNotExist()
        compose.onNodeWithText("Antwort zeigen").performClick()
        assertThat(actions.calls).containsExactly("reveal")
    }

    @Test
    fun aTurnedCardIsAssessedByTheLearner() {
        show(qa.copy(phase = StudyPhase.Answer, retry = true, hasChat = true))
        compose.onNodeWithText("Karte 3 von 20 · Wiederholung").assertIsDisplayed()
        compose.onNodeWithText("Antwort qa").assertIsDisplayed()
        compose.onNodeWithText("Nicht gewusst").performClick()
        compose.onNodeWithText("Gewusst").performClick()
        compose.onNodeWithContentDescription("Frage zur Karte, Chat vorhanden").performClick()
        assertThat(actions.calls).containsExactly("answer false", "answer true").inOrder()
        assertThat(chats).containsExactly("qa")
    }

    @Test
    fun largeFontsStackTheAssessment() {
        show(qa.copy(phase = StudyPhase.Answer), fontScale = 2f)
        compose.onNodeWithText("Gewusst").performClick()
        compose.onNodeWithText("Nicht gewusst").assertIsDisplayed()
        assertThat(actions.calls).containsExactly("answer true")
    }

    @Test
    fun multipleChoiceIsCheckedAsInStudy() {
        show(qa.copy(card = mc, phase = StudyPhase.Choosing()))
        compose.onNodeWithText("112").performClick()
        assertThat(actions.calls).containsExactly("toggle 1")
    }

    @Test
    fun aCheckedMultipleChoiceCardMovesOn() {
        show(qa.copy(card = mc, phase = StudyPhase.Checked(setOf(1))))
        compose.onNodeWithText("Richtig beantwortet").assertIsDisplayed()
        compose.onNodeWithText("Weiter").performClick()
        assertThat(actions.calls).containsExactly("next")
    }

    @Test
    fun theEndOfARoundOffersTheNextOne() {
        show(RoundFinished("San A", known = 15, total = 20, hasMore = true))
        compose.onNodeWithText("Runde geschafft").assertIsDisplayed()
        compose.onNodeWithText("15 von 20 auf Anhieb gewusst").assertIsDisplayed()
        compose.onNodeWithText("Weiter üben").performClick()
        compose.onNodeWithText("Zurück zur Übersicht").performClick()
        assertThat(actions.calls).containsExactly("nextRound")
        assertThat(backs).isEqualTo(1)
    }

    @Test
    fun nothingToPracticeOffersOnlyTheWayBack() {
        show(RoundFinished("San A", known = 0, total = 0, hasMore = false))
        compose.onNodeWithText("Hier gibt es nichts zu üben.").assertIsDisplayed()
        compose.onNodeWithText("Weiter üben").assertDoesNotExist()
    }

    @Test
    fun errorsOfferTheWayBack() {
        show(PracticeUiState.NotFound)
        compose.onNodeWithText("Deck nicht gefunden").assertIsDisplayed()
        compose.onNodeWithText("Zurück").performClick()
        assertThat(backs).isEqualTo(1)
    }

    private class RecordingPracticeActions : PracticeActions {
        val calls = mutableListOf<String>()

        override fun reveal() {
            calls += "reveal"
        }

        override fun toggle(option: Int) {
            calls += "toggle $option"
        }

        override fun answer(knew: Boolean) {
            calls += "answer $knew"
        }

        override fun next() {
            calls += "next"
        }

        override fun nextRound() {
            calls += "nextRound"
        }
    }
}
