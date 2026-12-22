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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.google.common.truth.Truth.assertThat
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

    @Test
    fun theExamDefaultsToThirtyQuestionsAndOffersAll() {
        show(DeckOptionsState.Loaded(deck, mixed))
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Prüfung starten"))
        compose
            .onNodeWithText("30")
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        compose.onNodeWithText("10").assertIsNotSelected()
        compose.onNodeWithText("Prüfung starten").performClick()
        compose.onNodeWithText("Anzahl Fragen (verfügbar: 125)").assertIsDisplayed()
        compose.onNodeWithText("Alle").performClick()
        compose.onNodeWithText("Prüfung starten").performClick()
        assertThat(started).containsExactly(DeckStart.Exam(30), DeckStart.Exam(125)).inOrder()
    }

    @Test
    fun aSmallDeckDefaultsToAllQuestions() {
        show(DeckOptionsState.Loaded(deck, mixed.copy(multipleChoiceCards = 12)), fontScale = 2f)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Prüfung starten"))
        compose.onNodeWithText("Alle").assertIsSelected()
        compose.onNodeWithText("20").assertDoesNotExist()
        compose.onNodeWithText("Prüfung starten").performClick()
        assertThat(started).containsExactly(DeckStart.Exam(12))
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
