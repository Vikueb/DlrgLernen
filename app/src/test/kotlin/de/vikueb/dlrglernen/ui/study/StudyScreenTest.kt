package de.vikueb.dlrglernen.ui.study

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.ContentFlag.Severity
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.format.NextDue
import de.vikueb.dlrglernen.ui.setThemed
import de.vikueb.dlrglernen.ui.study.StudyUiState.Studying
import de.vikueb.dlrglernen.ui.tutorial.LocalTutorialGuide
import de.vikueb.dlrglernen.ui.tutorial.StudyMoment
import de.vikueb.dlrglernen.ui.tutorial.TutorialGuide
import de.vikueb.dlrglernen.ui.tutorial.TutorialStop
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class StudyScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val intervals = AnswerIntervals(notKnown = Interval.LessThanMinute, known = Interval.Days(3))
    private val qa = card("qa").copy(sourceReference = "Teilnehmerunterlage S. 12")
    private val studying = Studying("San A", qa, StudyPhase.Question, reviewed = 2, remaining = 8, intervals = intervals)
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
        compose.onNodeWithText("Gewusst").assertDoesNotExist()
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
        compose.onNodeWithContentDescription("Nicht gewusst, nächste Wiederholung in weniger als einer Minute").performClick()
        compose.onNodeWithContentDescription("Gewusst, nächste Wiederholung in 3 Tagen").performClick()
        assertThat(actions.calls).containsExactly("answer false", "answer true").inOrder()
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
        compose.onNodeWithContentDescription("Gewusst,", substring = true).assertIsNotEnabled()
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
        // A wrong choice was not known, whatever the learner thinks.
        compose.onNodeWithText("Gewusst").assertDoesNotExist()
        compose.onNodeWithText("Weiter").performClick()
        swipe(1f)
        swipe(-1f)
        assertThat(actions.calls).containsExactly("answer false", "answer false")
    }

    private fun swipe(widths: Float) {
        compose.onNode(hasScrollAction()).performTouchInput {
            down(Offset(centerX, bottom - 50f))
            repeat(10) { moveBy(Offset(width * widths * 0.05f, 0f)) }
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun swipingTheRevealedCardAnswersIt() {
        show(studying.copy(phase = StudyPhase.Answer))
        swipe(1f)
        assertThat(actions.calls).containsExactly("answer true")
    }

    @Test
    fun theQuestionSideAndASavingCardCannotBeSwiped() {
        var state by mutableStateOf<StudyUiState>(studying)
        compose.setThemed { StudyScreen(state, actions, onBack = {}, onOpenChat = {}) }
        swipe(1f)
        state = studying.copy(phase = StudyPhase.Answer, saving = true)
        compose.waitForIdle()
        swipe(-1f)
        assertThat(actions.calls).isEmpty()
    }

    private fun swipeUp() = swipeVertically(up = true)

    private fun swipeVertically(up: Boolean) {
        compose.onNode(hasScrollAction()).performTouchInput {
            down(Offset(centerX, if (up) bottom - 50f else top + 50f))
            repeat(20) { moveBy(Offset(0f, (if (up) -10 else 10).dp.toPx())) }
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun aCardTurnedBackIsNoNewQuestionForTheTutorial() {
        val moments = mutableListOf<StudyMoment>()
        val guide = TutorialGuide(TutorialStop.STUDY, moments::add, onNext = {}, onSkip = {})
        var state by mutableStateOf<StudyUiState>(studying)
        compose.setThemed {
            CompositionLocalProvider(LocalTutorialGuide provides guide) { StudyScreen(state, actions, onBack = {}, onOpenChat = {}) }
        }
        state = studying.copy(phase = StudyPhase.Answer, answerSeen = true)
        compose.waitForIdle()
        state = studying.copy(phase = StudyPhase.Question, answerSeen = true)
        compose.waitForIdle()
        assertThat(moments).containsExactly(StudyMoment.QUESTION, StudyMoment.REVEALED, StudyMoment.TURNED_BACK).inOrder()
    }

    @Test
    fun swipingDownTurnsTheAnswerBackButNotACheckedChoiceNorWithButtonsOnly() {
        var state by mutableStateOf<StudyUiState>(studying.copy(phase = StudyPhase.Answer))
        var input by mutableStateOf(AnswerInputState())
        compose.setThemed { StudyScreen(state, actions, onBack = {}, onOpenChat = {}, input) }
        swipeVertically(up = false)
        assertThat(actions.calls).containsExactly("hide")
        state = studying.copy(card = card("mc", single), phase = StudyPhase.Checked(setOf(1)))
        compose.waitForIdle()
        swipeVertically(up = false)
        state = studying.copy(phase = StudyPhase.Answer)
        input = AnswerInputState(AnswerInput.BUTTONS)
        compose.waitForIdle()
        swipeVertically(up = false)
        assertThat(actions.calls).containsExactly("hide")
    }

    @Test
    fun swipingUpShowsTheAnswer() {
        showWith(AnswerInputState(), studying)
        compose.onNodeWithText("Antwort zeigen").assertIsDisplayed()
        swipeUp()
        assertThat(actions.calls).containsExactly("reveal")
    }

    @Test
    fun withButtonsOnlySwipingUpDoesNothing() {
        showWith(AnswerInputState(AnswerInput.BUTTONS), studying)
        swipeUp()
        assertThat(actions.calls).isEmpty()
        compose.onNodeWithText("Antwort zeigen").performClick()
        assertThat(actions.calls).containsExactly("reveal")
    }

    @Test
    fun withSwipingOnlyAHintReplacesShowAnswer() {
        showWith(AnswerInputState(AnswerInput.SWIPE), studying)
        compose.onNodeWithText("Antwort zeigen").assertDoesNotExist()
        compose.onNodeWithText("↑ Nach oben wischen für die Antwort").assertIsDisplayed()
        swipeUp()
        assertThat(actions.calls).containsExactly("reveal")
    }

    @Test
    fun aChoiceIsCheckedBySwipingUpOnceSomethingIsSelected() {
        var state by mutableStateOf<StudyUiState>(studying.copy(card = card("mc", single), phase = StudyPhase.Choosing()))
        compose.setThemed { StudyScreen(state, actions, onBack = {}, onOpenChat = {}, AnswerInputState(AnswerInput.SWIPE)) }
        compose.onNodeWithText("Wähle zuerst eine Antwort aus.").assertIsDisplayed()
        swipeUp()
        assertThat(actions.calls).isEmpty()
        state = studying.copy(card = card("mc", single), phase = StudyPhase.Choosing(setOf(1)))
        compose.onNodeWithText("↑ Nach oben wischen zum Prüfen").assertIsDisplayed()
        swipeUp()
        assertThat(actions.calls).containsExactly("reveal")
    }

    @Test
    fun withTalkBackShowAnswerStaysEvenWithSwipingOnly() {
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setTouchExplorationEnabled(true)
        showWith(AnswerInputState(AnswerInput.SWIPE), studying)
        compose.onNodeWithText("Antwort zeigen").assertIsDisplayed()
        shadowOf(manager).setTouchExplorationEnabled(false)
    }

    private fun showWith(
        input: AnswerInputState,
        state: StudyUiState = studying.copy(phase = StudyPhase.Answer),
        chosen: MutableList<AnswerInput> = mutableListOf(),
    ) = compose.setThemed { StudyScreen(state, actions, onBack = {}, onOpenChat = {}, input, onChooseInput = { chosen += it }) }

    @Test
    fun withButtonsOnlyTheCardStays() {
        showWith(AnswerInputState(AnswerInput.BUTTONS))
        swipe(1f)
        assertThat(actions.calls).isEmpty()
        compose.onNodeWithText("Gewusst").performClick()
        assertThat(actions.calls).containsExactly("answer true")
    }

    @Test
    fun withSwipingOnlyAHintReplacesTheButtons() {
        showWith(AnswerInputState(AnswerInput.SWIPE))
        compose.onNodeWithText("Gewusst").assertDoesNotExist()
        compose.onNodeWithText("← Nicht gewusst · Gewusst →").assertIsDisplayed()
        swipe(-1f)
        assertThat(actions.calls).containsExactly("answer false")
    }

    @Test
    fun withTalkBackTheButtonsStayEvenWithSwipingOnly() {
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setTouchExplorationEnabled(true)
        showWith(AnswerInputState(AnswerInput.SWIPE))
        compose.onNodeWithText("Gewusst").assertIsDisplayed()
        shadowOf(manager).setTouchExplorationEnabled(false)
    }

    @Test
    fun theFirstRevealedCardAsksHowToAnswer() {
        val chosen = mutableListOf<AnswerInput>()
        showWith(AnswerInputState(ask = true), chosen = chosen)
        compose.onNodeWithText("Wie möchtest du antworten?").assertIsDisplayed()
        compose.onNodeWithText("Nur Knöpfe").performClick()
        assertThat(chosen).isEmpty()
        compose.onNodeWithText("Übernehmen").performClick()
        assertThat(chosen).containsExactly(AnswerInput.BUTTONS)
    }

    @Test
    fun theQuestionSideDoesNotAsk() {
        showWith(AnswerInputState(ask = true), studying)
        compose.onNodeWithText("Wie möchtest du antworten?").assertDoesNotExist()
    }

    @Test
    fun theSameCardComingBackStartsAfresh() {
        var state by mutableStateOf<StudyUiState>(studying.copy(phase = StudyPhase.Answer))
        compose.setThemed { StudyScreen(state, actions, onBack = {}, onOpenChat = {}) }
        swipe(-1f)
        state = studying.copy(reviewed = 3)
        compose.onNodeWithText("Frage qa").assertIsDisplayed()
    }

    @Test
    fun theLastAnswerCanBeUndone() {
        show(studying.copy(lastAnswer = LastAnswer(knew = false, number = 1)))
        compose.onNodeWithText("Als „Nicht gewusst“ gewertet").assertIsDisplayed()
        compose.onNodeWithText("Rückgängig").performClick()
        compose.waitForIdle()
        assertThat(actions.calls).containsExactly("undo")
    }

    @Test
    fun theUndoMessageGoesAwayByItself() {
        show(StudyUiState.Finished("San A", 5, NextDue.Tomorrow, lastAnswer = LastAnswer(knew = true, number = 1)))
        compose.onNodeWithText("Als „Gewusst“ gewertet").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(15_000)
        compose.waitForIdle()
        assertThat(actions.calls).containsExactly("lastAnswerShown")
    }

    @Test
    fun aFailedUndoOffersARetry() {
        show(studying.copy(lastAnswer = LastAnswer(knew = true, number = 2, undoFailed = true)))
        compose.onNodeWithText("Bewertung konnte nicht zurückgenommen werden.").assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performClick()
        compose.waitForIdle()
        assertThat(actions.calls).containsExactly("undo")
    }

    @Test
    fun theThinkingTimeRunsWhileTheScreenIsStarted() {
        show(studying)
        compose.waitForIdle()
        assertThat(actions.visibility).containsExactly("visible")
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
        show(studying.copy(phase = StudyPhase.Answer, failedSave = FailedSave(knew = true, attempt = 1)))
        compose.onNodeWithText("Bewertung konnte nicht gespeichert werden.").assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performClick()
        compose.waitForIdle()
        assertThat(actions.calls).containsExactly("answer true")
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
        listOf("Nicht gewusst", "Gewusst").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    private class RecordingActions : StudyActions {
        val calls = mutableListOf<String>()
        val visibility = mutableListOf<String>()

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

        override fun questionVisible() {
            visibility += "visible"
        }

        override fun questionHidden() {
            visibility += "hidden"
        }

        override fun saveErrorShown() {
            calls += "shown"
        }
    }
}
