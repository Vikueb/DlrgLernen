package de.vikueb.dlrglernen.ui.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.practice.PracticeUiState.Practicing
import de.vikueb.dlrglernen.ui.practice.PracticeUiState.RoundFinished
import de.vikueb.dlrglernen.ui.setThemed
import de.vikueb.dlrglernen.ui.study.AnswerInputState
import de.vikueb.dlrglernen.ui.study.LastAnswer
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
    fun aWrongMultipleChoiceCardMovesOnAsMissed() {
        show(qa.copy(card = mc, phase = StudyPhase.Checked(setOf(0))))
        compose.onNodeWithText("Nicht ganz richtig").assertIsDisplayed()
        compose.onNodeWithText("Weiter").performClick()
        assertThat(actions.calls).containsExactly("answer false")
    }

    @Test
    fun aRightMultipleChoiceCardMayHaveBeenGuessed() {
        show(qa.copy(card = mc, phase = StudyPhase.Checked(setOf(1))))
        compose.onNodeWithText("Nicht gewusst").performClick()
        compose.onNodeWithText("Gewusst").performClick()
        assertThat(actions.calls).containsExactly("answer false", "answer true").inOrder()
    }

    @Test
    fun aTurnedCardCanBeSwiped() {
        show(qa.copy(phase = StudyPhase.Answer))
        compose.onNode(hasScrollAction()).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-width * 0.05f, 0f)) }
            up()
        }
        compose.waitForIdle()
        assertThat(actions.calls).containsExactly("answer false")
    }

    @Test
    fun aTurnedCardTurnsBackBySwipingDown() {
        show(qa.copy(phase = StudyPhase.Answer))
        compose.onNode(hasScrollAction()).performTouchInput {
            down(Offset(centerX, top + 50f))
            repeat(20) { moveBy(Offset(0f, 10.dp.toPx())) }
            up()
        }
        compose.waitForIdle()
        assertThat(actions.calls).containsExactly("hide")
    }

    @Test
    fun theFirstRevealedCardAsksHowToAnswerAndTheChoiceApplies() {
        val chosen = mutableListOf<AnswerInput>()
        var input by mutableStateOf(AnswerInputState(ask = true))
        compose.setThemed {
            PracticeScreen(qa.copy(phase = StudyPhase.Answer), actions, onBack = {}, onOpenChat = {}, input, onChooseInput = {
                chosen += it
                input = AnswerInputState(it)
            })
        }
        compose.onNodeWithText("Nur wischen").performClick()
        compose.onNodeWithText("Übernehmen").performClick()
        assertThat(chosen).containsExactly(AnswerInput.SWIPE)
        compose.onNodeWithText("Wie möchtest du antworten?").assertDoesNotExist()
        compose.onNodeWithText("Nicht gewusst").assertDoesNotExist()
    }

    @Test
    fun theLastAnswerCanBeUndone() {
        show(RoundFinished("San A", known = 1, total = 1, hasMore = false, lastAnswer = LastAnswer(knew = true, number = 1)))
        compose.onNodeWithText("Rückgängig").performClick()
        compose.waitForIdle()
        assertThat(actions.calls).containsExactly("undo")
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

        override fun hide() {
            calls += "hide"
        }

        override fun toggle(option: Int) {
            calls += "toggle $option"
        }

        override fun answer(knew: Boolean) {
            calls += "answer $knew"
        }

        override fun undo() {
            calls += "undo"
        }

        override fun lastAnswerShown() {
            calls += "lastAnswerShown"
        }

        override fun nextRound() {
            calls += "nextRound"
        }
    }
}
