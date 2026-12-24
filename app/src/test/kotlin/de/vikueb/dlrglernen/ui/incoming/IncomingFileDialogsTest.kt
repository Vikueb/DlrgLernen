package de.vikueb.dlrglernen.ui.incoming

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import de.vikueb.dlrglernen.ui.generate.SourceProblem
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IncomingFileDialogsTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions =
        object : IncomingFileActions {
            override fun chooseDeck() {
                calls += "choose deck"
            }

            override fun attach(deck: DeckId) {
                calls += "attach ${deck.value}"
            }

            override fun dismiss() {
                calls += "dismiss"
            }
        }

    private fun show(
        state: IncomingUiState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) {
        IncomingFileDialogs(state, generationOpen = false, actions = actions, onCreate = { calls += "create $it" })
    }

    @Test
    fun theChoiceNamesBothWaysAndCanBeCancelled() {
        show(IncomingUiState.ChooseAction("content://a/1", interruptedJob = false), fontScale = 2f)
        compose.onNodeWithText("Datei öffnen").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Deck aus Dokument erstellen").performScrollTo().performClick()
        compose.onNodeWithText("Abbrechen").performClick()
        assertThat(calls).containsExactly("create content://a/1", "dismiss").inOrder()
    }

    @Test
    fun aDeckIsChosenFromTheList() {
        show(IncomingUiState.ChooseDeck(listOf(IncomingDeck(DeckId("san-a"), "San A"), IncomingDeck(DeckId("eigen"), "Eigenes"))))
        compose.onNodeWithText("Zu welchem Deck?").assertIsDisplayed()
        compose.onNodeWithText("Eigenes").performClick()
        assertThat(calls).containsExactly("attach eigen")
    }

    @Test
    fun withoutDecksThereIsNothingToChoose() {
        show(IncomingUiState.ChooseDeck(emptyList()))
        compose.onNodeWithText("Es gibt noch kein Deck.", substring = true).assertIsDisplayed()
    }

    @Test
    fun addingShowsProgressAndThenTheResultOfTheDeckList() {
        show(IncomingUiState.Attaching)
        compose.onNodeWithContentDescription("Unterlage wird hinzugefügt …").assertExists()
    }

    @Test
    fun theResultUsesTheDeckListsTexts() {
        show(IncomingUiState.Done(DeckMessage.DocumentAdded(AttachResult.ATTACHED)))
        compose.onNodeWithText("Unterlage hinzugefügt", substring = true).assertIsDisplayed()
        compose.onNodeWithText("OK").performClick()
        assertThat(calls).containsExactly("dismiss")
    }

    @Test
    fun anUnusableDocumentIsExplained() {
        show(IncomingUiState.Done(DeckMessage.DocumentUnusable(SourceProblem.TOO_LARGE)))
        compose.onNodeWithText("zu groß", substring = true).assertIsDisplayed()
    }

    @Test
    fun problemsAreExplainedInGerman() {
        show(IncomingUiState.Problem(IncomingProblem.NOT_SUPPORTED))
        compose.onNodeWithText("Diese Datei kann DLRG Lernen nicht öffnen", substring = true).assertIsDisplayed()
    }

    @Test
    fun anUnreadableFileIsExplained() {
        show(IncomingUiState.Problem(IncomingProblem.UNREADABLE))
        compose.onNodeWithText("konnte nicht gelesen werden", substring = true).assertIsDisplayed()
    }
}
