package de.vikueb.dlrglernen.ui.study

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.ContentFlag.Severity
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.format.NextDue
import de.vikueb.dlrglernen.ui.setThemed
import de.vikueb.dlrglernen.ui.study.StudyUiState.Studying
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StudyScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val intervals =
        mapOf(
            Rating.AGAIN to Interval.LessThanMinute,
            Rating.HARD to Interval.Minutes(10),
            Rating.GOOD to Interval.Days(3),
            Rating.EASY to Interval.Months(2),
        )
    private val qa = card("qa").copy(sourceReference = "Teilnehmerunterlage S. 12")
    private val studying = Studying("San A", qa, StudyPhase.Question, intervals, reviewed = 2, remaining = 8)
    private val single = MultipleChoice("Notruf?", listOf("110", "112", "19222"), setOf(1), explanation = "112 ist europaweit.")
    private val multiple = MultipleChoice("Welche?", listOf("A", "B", "C"), setOf(0, 2))

    private val actions = RecordingActions()
    private var backs = 0
    private val chats = mutableListOf<String>()

    private fun show(
        state: StudyUiState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) { StudyScreen(state, actions, onBack = { backs++ }, onOpenChat = { chats += it.value }) }

    @Test
    fun questionHidesTheAnswerAndOffersToShowIt() {
        show(studying)
        compose.onNodeWithText("Frage qa").assertIsDisplayed()
        compose.onNodeWithText("Antwort qa").assertDoesNotExist()
        compose.onNodeWithText("Gut").assertDoesNotExist()
        compose.onNodeWithText("Quelle: Teilnehmerunterlage S. 12").assertDoesNotExist()

        compose.onNodeWithText("Antwort zeigen").performClick()
        compose.onNodeWithText("Frage qa").performClick()
        assertThat(actions.calls).containsExactly("reveal", "reveal")
    }

    @Test
    fun answerShowsQuestionAnswerSourceAndRatings() {
        show(studying.copy(phase = StudyPhase.Answer))
        compose.onNodeWithText("Frage qa").assertIsDisplayed()
        compose.onNodeWithText("Antwort qa").assertIsDisplayed()
        compose.onNodeWithText("Quelle: Teilnehmerunterlage S. 12").assertIsDisplayed()
        compose.onNodeWithContentDescription("Gut, nächste Wiederholung in 3 Tagen").performClick()
        assertThat(actions.calls).containsExactly("rate GOOD")
    }

    @Test
    fun aNewCardTakesTheFocusOnItsQuestionHeading() {
        show(studying)
        compose
            .onNodeWithText("Frage qa", useUnmergedTree = true)
            .assertIsFocused()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test
    fun revealingKeepsTheFocusOnTheSameQuestionNode() {
        var state by mutableStateOf<StudyUiState>(studying)
        compose.setThemed { StudyScreen(state, actions, onBack = {}, onOpenChat = {}) }
        val before =
            compose
                .onNodeWithText("Frage qa", useUnmergedTree = true)
                .assertIsFocused()
                .fetchSemanticsNode()
                .id

        state = studying.copy(phase = StudyPhase.Answer)
        compose.waitForIdle()

        val after =
            compose
                .onNodeWithText("Frage qa", useUnmergedTree = true)
                .assertIsFocused()
                .fetchSemanticsNode()
                .id
        assertThat(after).isEqualTo(before)
    }

    @Test
    fun multipleChoiceQuestionIsAFocusedHeadingToo() {
        show(studying.copy(card = card("mc", single), phase = StudyPhase.Choosing()))
        compose.onNodeWithText("Notruf?", useUnmergedTree = true).assertIsFocused()
    }

    @Test
    fun theNextCardStartsUnturnedAtTheTop() {
        val long = card("long", QuestionAnswer("Lange Frage", List(80) { "Zeile $it" }.joinToString("\n")))
        var state by mutableStateOf<StudyUiState>(studying.copy(card = long, phase = StudyPhase.Answer))
        compose.setThemed { StudyScreen(state, actions, onBack = {}, onOpenChat = {}) }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Zeile 79", substring = true))
        assertThat(scrollPosition()).isGreaterThan(0f)

        state = studying.copy(card = card("next"))
        compose.onNodeWithText("Frage next").assertIsDisplayed()
        assertThat(scrollPosition()).isEqualTo(0f)
        compose.onNodeWithText("Antwort").assertDoesNotExist()
    }

    private fun scrollPosition() =
        compose
            .onNode(hasScrollAction())
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    @Test
    fun noSourceLineWithoutASource() {
        show(studying.copy(card = card("x"), phase = StudyPhase.Answer))
        compose.onNodeWithText("Quelle:", substring = true).assertDoesNotExist()
    }

    @Test
    fun ratingsAreDisabledWhileSaving() {
        show(studying.copy(phase = StudyPhase.Answer, saving = true))
        compose.onNodeWithContentDescription("Gut", substring = true).assertIsNotEnabled()
    }

    @Test
    fun progressIsDescribedAndTheRemainingCardsCounted() {
        show(studying)
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "2 von 10 Karten")).assertExists()
        compose.onNodeWithText("Noch 8").assertIsDisplayed()
        compose.onNodeWithText("San A").assertIsDisplayed()
    }

    @Test
    fun theChatOpensOnlyOnceTheSolutionIsShown() {
        var state by mutableStateOf<StudyUiState>(studying)
        compose.setThemed { StudyScreen(state, actions, onBack = {}, onOpenChat = { chats += it.value }) }
        compose.onNodeWithContentDescription("Frage zur Karte").assertDoesNotExist()

        compose.runOnIdle { state = studying.copy(phase = StudyPhase.Answer) }
        compose.onNodeWithContentDescription("Frage zur Karte").performClick()
        assertThat(chats).containsExactly("qa")

        compose.runOnIdle { state = studying.copy(card = card("mc", single), phase = StudyPhase.Choosing()) }
        compose.onNodeWithContentDescription("Frage zur Karte").assertDoesNotExist()
        compose.runOnIdle { state = studying.copy(card = card("mc", single), phase = StudyPhase.Checked(setOf(1))) }
        compose.onNodeWithContentDescription("Frage zur Karte").assertExists()
    }

    @Test
    fun anExistingChatIsMarked() {
        show(studying.copy(phase = StudyPhase.Answer, hasChat = true))
        compose.onNodeWithContentDescription("Frage zur Karte, Chat vorhanden").assertExists()
    }

    @Test
    fun singleAnswerUsesRadioButtonsAndCheckNeedsASelection() {
        show(studying.copy(card = card("mc", single), phase = StudyPhase.Choosing()))
        assertThat(compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).fetchSemanticsNodes())
            .hasSize(3)
        compose.onNodeWithText("Mehrere Antworten sind richtig.").assertDoesNotExist()
        compose.onNodeWithText("Prüfen").assertIsNotEnabled()

        compose.onNodeWithText("112").performClick()
        assertThat(actions.calls).containsExactly("toggle 1")
    }

    @Test
    fun severalAnswersUseCheckboxesWithAHint() {
        show(studying.copy(card = card("mc", multiple), phase = StudyPhase.Choosing(setOf(0))))
        assertThat(compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)).fetchSemanticsNodes())
            .hasSize(3)
        compose.onNodeWithText("Mehrere Antworten sind richtig.").assertIsDisplayed()
        compose.onNodeWithText("Prüfen").assertIsEnabled().performClick()
        assertThat(actions.calls).containsExactly("reveal")
    }

    @Test
    fun checkedChoiceMarksWrongAndMissedOptionsAndLocksThem() {
        show(studying.copy(card = card("mc", single), phase = StudyPhase.Checked(setOf(0))))
        compose.onNodeWithText("Nicht ganz richtig").assertIsDisplayed()
        compose.onNodeWithText("Falsch").assertIsDisplayed()
        compose.onNodeWithText("Richtige Antwort").assertIsDisplayed()
        compose.onNodeWithText("112 ist europaweit.").assertIsDisplayed()
        // Locked, but not announced as "deaktiviert".
        compose.onNodeWithText("110").assertHasNoClickAction().assertIsEnabled()
        compose.onNodeWithText("Gut").assertIsDisplayed()
    }

    @Test
    fun correctChoiceIsConfirmed() {
        show(studying.copy(card = card("mc", single), phase = StudyPhase.Checked(setOf(1))))
        compose.onNodeWithText("Richtig beantwortet").assertIsDisplayed()
        compose.onNodeWithText("Richtig").assertIsDisplayed()
    }

    @Test
    fun flagsAppearAfterRevealingButAWarningIsTeasedBefore() {
        val flagged =
            qa.copy(
                contentFlags =
                    listOf(
                        ContentFlag(Severity.INFO, "Von der AI ergänzt.", Provenance.AI),
                        ContentFlag(Severity.WARNING, "Neue Leitlinie.", Provenance.AUTHOR),
                    ),
            )
        show(studying.copy(card = flagged))
        compose.onNodeWithText("Zu dieser Karte gibt es einen wichtigen Hinweis.").assertIsDisplayed()
        compose.onNodeWithText("Neue Leitlinie.").assertDoesNotExist()
    }

    @Test
    fun revealedFlagsShowTheirTitles() {
        val flagged =
            qa.copy(
                contentFlags =
                    listOf(
                        ContentFlag(Severity.INFO, "Von der AI ergänzt.", Provenance.AI),
                        ContentFlag(Severity.WARNING, "Neue Leitlinie.", Provenance.AUTHOR),
                    ),
            )
        show(studying.copy(card = flagged, phase = StudyPhase.Answer))
        compose.onNodeWithText("Zu dieser Karte gibt es einen wichtigen Hinweis.").assertDoesNotExist()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Wichtiger Hinweis"))
        compose.onNodeWithText("Neue Leitlinie.").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Hinweis"))
        compose.onNodeWithText("Automatisch erstellt – bitte mit aktuellen Leitlinien prüfen.").assertExists()
    }

    @Test
    fun failedSaveOffersARetry() {
        show(studying.copy(phase = StudyPhase.Answer, failedSave = FailedSave(Rating.HARD, attempt = 1)))
        compose.onNodeWithText("Bewertung konnte nicht gespeichert werden.").assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performClick()
        compose.waitForIdle()
        assertThat(actions.calls).containsExactly("rate HARD")
    }

    @Test
    fun finishedShowsTheCountAndTheNextDueTime() {
        show(StudyUiState.Finished("San A", 5, NextDue.InMinutes(45)))
        compose.onNodeWithText("Geschafft!").assertIsDisplayed()
        compose.onNodeWithText("Du hast 5 Karten wiederholt.").assertIsDisplayed()
        compose.onNodeWithText("Nächste Karte in 45 min").assertIsDisplayed()
        compose.onNodeWithText("Zurück zur Übersicht").performClick()
        assertThat(backs).isEqualTo(1)
    }

    @Test
    fun theMultipleChoiceFilterIsShownWhileStudying() {
        show(studying.copy(multipleChoiceOnly = true))
        compose.onNodeWithText("Nur Multiple Choice").assertIsDisplayed()
    }

    @Test
    fun aFilteredFinishSaysThatOtherCardsAreStillDue() {
        show(StudyUiState.Finished("San A", 5, NextDue.Tomorrow, multipleChoiceOnly = true, othersDue = true))
        compose.onNodeWithText("Nur Multiple Choice").assertIsDisplayed()
        compose.onNodeWithText("Andere Karten sind noch fällig.").assertIsDisplayed()
    }

    @Test
    fun finishedWithoutReviewsSaysThereWasNothingToStudy() {
        show(StudyUiState.Finished("San A", 0, NextDue.None))
        compose.onNodeWithText("Hier gibt es gerade nichts zu lernen.").assertIsDisplayed()
        compose.onNodeWithText("Keine weiteren Karten geplant.").assertIsDisplayed()
    }

    @Test
    fun loadingAndErrorStates() {
        show(StudyUiState.Loading)
        compose.onNodeWithText("Lernkarten werden geladen …").assertIsDisplayed()
    }

    @Test
    fun notFoundLeadsBack() {
        show(StudyUiState.NotFound)
        compose.onNodeWithText("Deck nicht gefunden").assertIsDisplayed()
        compose.onNodeWithText("Zurück").performClick()
        compose.onNodeWithContentDescription("Zurück").performClick()
        assertThat(backs).isEqualTo(2)
    }

    @Test
    fun loadFailureIsShown() {
        show(StudyUiState.LoadFailed)
        compose.onNodeWithText("Lernkarten konnten nicht geladen werden").assertIsDisplayed()
    }

    @Test
    fun actionsStayReachableWithDoubleFontSize() {
        show(studying, fontScale = 2f)
        compose.onNodeWithText("Antwort zeigen").assertIsDisplayed()
    }

    @Test
    fun ratingsStayReachableWithDoubleFontSize() {
        show(studying.copy(phase = StudyPhase.Answer), fontScale = 2f)
        listOf("Nochmal", "Schwer", "Gut", "Einfach").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    private class RecordingActions : StudyActions {
        val calls = mutableListOf<String>()

        override fun reveal() {
            calls += "reveal"
        }

        override fun toggle(option: Int) {
            calls += "toggle $option"
        }

        override fun rate(rating: Rating) {
            calls += "rate $rating"
        }

        override fun saveErrorShown() {
            calls += "shown"
        }
    }
}
