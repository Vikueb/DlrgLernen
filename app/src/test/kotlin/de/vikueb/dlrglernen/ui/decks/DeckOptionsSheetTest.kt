package de.vikueb.dlrglernen.ui.decks

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.exam.ExamSettings
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.session.StudyCounts
import de.vikueb.dlrglernen.domain.session.StudyOptions
import de.vikueb.dlrglernen.ui.format.NextDue
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeckOptionsSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val deck =
        DeckItem(DeckId("san-a"), "San A", "", 3, 20, 10, 434, NextDue.None, DeckCategory.SANITAETSWESEN, Deck.Origin.BUNDLED)
    private val mixed = StudyOptions(StudyCounts(3, 20, null), StudyCounts(0, 0, null), multipleChoiceCards = 125, activeCards = 434)
    private val started = mutableListOf<DeckStart>()

    private fun show(
        state: DeckOptionsState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) { DeckOptionsContent(state, onStart = { started += it }) }

    @Test
    fun studiesWithTodaysCountsAndTheFilterChangesThem() {
        show(DeckOptionsState.Loaded(deck, mixed))
        compose.onNodeWithText("Lernoptionen").assertIsDisplayed()
        compose.onNodeWithText("3 fällig · 20 neu").assertIsDisplayed()
        compose.onNodeWithText("Lernen").performClick()

        compose
            .onNodeWithText("Nur Multiple Choice (125)")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .performClick()
        compose.onNodeWithText("Für heute erledigt").assertIsDisplayed()
        compose.onNodeWithText("Lernen").assertIsNotEnabled()
        compose.onNodeWithText("Trotzdem üben").assertIsEnabled().performClick()

        assertThat(started).containsExactly(DeckStart.Study(false), DeckStart.Practice(true)).inOrder()
    }

    @Test
    fun theFilterIsHiddenWithoutAMixOfCardTypes() {
        show(DeckOptionsState.Loaded(deck, mixed.copy(multipleChoiceCards = 0)))
        compose.onNodeWithText("Nur Multiple Choice", substring = true).assertDoesNotExist()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Dieses Deck hat keine Multiple-Choice-Fragen."))
        compose.onNodeWithText("Prüfung starten").assertDoesNotExist()
    }

    private fun loaded(
        exam: ExamSettings,
        available: Int = 125,
    ) = DeckOptionsState.Loaded(deck, mixed.copy(multipleChoiceCards = available), exam)

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label, substring = true))

    private fun scrollToStart() = compose.onNode(hasScrollAction()).performScrollToNode(hasText("Prüfung starten"))

    private fun start() = compose.onNodeWithText("Prüfung starten").performScrollTo().performClick()

    @Test
    fun theExamOffersTwentyThirtyFiftyAndAllWithTheGivenDefaults() {
        show(loaded(ExamSettings(20, 90)))
        scrollToStart()
        compose
            .onNodeWithText("20")
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        compose.onNodeWithText("30").assertIsNotSelected()
        compose.onNodeWithText("50").assertIsNotSelected()
        compose.onNodeWithText("10").assertDoesNotExist()
        compose.onNodeWithText("Anzahl Fragen (verfügbar: 125)").assertIsDisplayed()
        field("Eigene Anzahl").assert(hasText("20", substring = true).not())
        field("Bestehensgrenze in %").assert(hasText("90", substring = true))
        start()

        compose.onNodeWithText("Alle").performScrollTo().performClick()
        start()

        assertThat(started).containsExactly(DeckStart.Exam(20, 90), DeckStart.Exam(125, 90)).inOrder()
    }

    @Test
    fun aCustomCountReplacesThePresetAndAPresetClearsIt() {
        show(loaded(ExamSettings(20, 90)))
        field("Eigene Anzahl").performScrollTo().performTextInput("4a5")
        field("Eigene Anzahl").assert(hasText("45", substring = true))
        compose.onNodeWithText("20").assertIsNotSelected()
        start()

        compose.onNodeWithText("30").performScrollTo().performClick()
        field("Eigene Anzahl").assert(hasText("45", substring = true).not())
        start()

        assertThat(started).containsExactly(DeckStart.Exam(45, 90), DeckStart.Exam(30, 90)).inOrder()
    }

    @Test
    fun anInvalidCountIsExplainedAndBlocksTheStart() {
        show(loaded(ExamSettings(20, 90)), fontScale = 2f)
        field("Eigene Anzahl").performScrollTo().performTextInput("200")

        compose.onNodeWithText("Bitte eine Zahl eingeben, erlaubt: 1 bis 125").performScrollTo().assertIsDisplayed()
        field("Eigene Anzahl").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        compose.onNodeWithText("Prüfung starten").performScrollTo().assertIsNotEnabled()

        field("Eigene Anzahl").performTextReplacement("0")
        compose.onNodeWithText("Prüfung starten").assertIsNotEnabled()
        assertThat(started).isEmpty()
    }

    @Test
    fun thePassMarkIsEditableFromOneToHundred() {
        show(loaded(ExamSettings(20, 90)))
        val mark = field("Bestehensgrenze in %")
        mark.performScrollTo().performTextReplacement("101")
        compose.onNodeWithText("Bitte eine Zahl eingeben, erlaubt: 1 bis 100").performScrollTo().assertIsDisplayed()
        mark.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        compose.onNodeWithText("Prüfung starten").assertIsNotEnabled()

        mark.performTextReplacement("75")
        mark.performImeAction()
        start()

        assertThat(started).containsExactly(DeckStart.Exam(20, 75))
    }

    @Test
    fun theLastSettingsOfTheDeckArePrefilled() {
        show(loaded(ExamSettings(45, 80)))
        field("Eigene Anzahl").performScrollTo().assert(hasText("45", substring = true))
        field("Bestehensgrenze in %").assert(hasText("80", substring = true))
        compose.onNodeWithText("20").assertIsNotSelected()
        start()
        assertThat(started).containsExactly(DeckStart.Exam(45, 80))
    }

    @Test
    fun aSmallDeckOffersOnlyAll() {
        show(loaded(ExamSettings(12, 90), available = 12), fontScale = 2f)
        scrollToStart()
        compose.onNodeWithText("Alle").assertIsSelected()
        compose.onNodeWithText("20").assertDoesNotExist()
        start()
        assertThat(started).containsExactly(DeckStart.Exam(12, 90))
    }

    @Test
    fun loadingAndFailureAreShown() {
        show(DeckOptionsState.Loading(deck))
        compose.onNodeWithContentDescription("Lernoptionen werden geladen …").assertExists()
        compose.onNodeWithText("Lernen").assertDoesNotExist()
    }

    @Test
    fun aFailureIsShown() {
        show(DeckOptionsState.Failed(deck))
        compose.onNodeWithText("Lernoptionen konnten nicht geladen werden.").assertIsDisplayed()
    }
}
