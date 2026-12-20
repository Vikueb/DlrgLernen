package de.vikueb.dlrglernen.ui.browser

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class CardDetailScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val flag = ContentFlag(ContentFlag.Severity.WARNING, "Neue Leitlinie 2025", Provenance.AUTHOR, "ERC 2025")
    private val qa =
        card("qa").copy(sourceReference = "Teilnehmerunterlage S. 12", tags = listOf("HLW", "Atmung"), contentFlags = listOf(flag))
    private val mc =
        card("mc", MultipleChoice("Welche?", listOf("A", "B", "C"), setOf(0, 2), explanation = "A und C stimmen."))
    private var backs = 0
    private var chats = 0

    private fun show(
        state: CardDetailUiState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) { CardDetailScreen(state, onBack = { backs++ }, onOpenChat = { chats++ }) }

    @Test
    fun questionAnswerCardShowsEverythingIncludingFlagsRightAway() {
        show(CardDetailUiState.Content(qa, LearningState.New))
        compose.onNodeWithText("Frage qa").assertIsDisplayed()
        compose.onNodeWithText("Antwort qa").assertIsDisplayed()
        compose.onNodeWithText("Wichtiger Hinweis").assertIsDisplayed()
        compose.onNodeWithText("Neue Leitlinie 2025", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Quelle: Teilnehmerunterlage S. 12").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Themen: HLW, Atmung").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Lernstand").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Neu – noch nicht gelernt").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun multipleChoiceMarksExactlyTheCorrectOptions() {
        show(CardDetailUiState.Content(mc, LearningState.New))
        compose.onAllNodesWithText("Richtige Antwort").assertCountEquals(2)
        compose.onNode(hasText("A") and hasText("Richtige Antwort")).assertExists()
        compose.onNode(hasText("B") and hasText("Richtige Antwort")).assertDoesNotExist()
        compose.onNode(hasText("C") and hasText("Richtige Antwort")).assertExists()
        compose.onNodeWithText("A und C stimmen.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun learnedCardShowsDateAndCounts() {
        show(CardDetailUiState.Content(qa, LearningState.Learned(LocalDate.parse("2026-12-24"), reps = 4, lapses = 1)))
        compose.onNodeWithText("Nächste Wiederholung: 24.12.2026").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Wiederholungen: 4").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Vergessen: 1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun withoutAChatTheCardCanBeAskedAbout() {
        show(CardDetailUiState.Content(qa, LearningState.New))
        compose.onNodeWithText("Frage zur Karte").performScrollTo().performClick()
        assertThat(chats).isEqualTo(1)
        compose.onNodeWithText("Chat fortsetzen").assertDoesNotExist()
    }

    @Test
    fun anExistingChatCanBeContinued() {
        show(CardDetailUiState.Content(qa, LearningState.New, chatMessages = 4))
        compose.onNodeWithText("Chat fortsetzen").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("4 Nachrichten").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun missingCardOffersTheWayBack() {
        show(CardDetailUiState.NotFound)
        compose.onNodeWithText("Karte nicht gefunden").assertIsDisplayed()
        compose.onNodeWithText("Zurück").performClick()
        assertThat(backs).isEqualTo(1)
    }

    @Test
    fun loadingAndErrorStates() {
        show(CardDetailUiState.Loading)
        compose.onNodeWithText("Karte wird geladen …").assertIsDisplayed()
    }

    @Test
    fun errorState() {
        show(CardDetailUiState.LoadFailed)
        compose.onNodeWithText("Karte konnte nicht geladen werden").assertIsDisplayed()
    }

    @Test
    fun doubleFontSizeStillShowsTheLearningState() {
        show(CardDetailUiState.Content(mc, LearningState.New), fontScale = 2f)
        compose.onNodeWithText("Neu – noch nicht gelernt").performScrollTo().assertIsDisplayed()
    }
}
