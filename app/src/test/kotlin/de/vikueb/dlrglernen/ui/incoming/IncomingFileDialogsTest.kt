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
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.ui.ai.GenerationAccess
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

            override fun resumeJob() {
                calls += "resume"
            }

            override fun askDiscard() {
                calls += "ask discard"
            }

            override fun discardAndCreate() {
                calls += "discard"
            }

            override fun cancelDiscard() {
                calls += "cancel discard"
            }
        }

    private fun show(
        state: IncomingUiState,
        fontScale: Float = 1f,
        generationOpen: Boolean = false,
        generation: GenerationAccess = GenerationAccess.AVAILABLE,
    ) = compose.setThemed(fontScale) {
        IncomingFileDialogs(state, generationOpen, generation, actions = actions, onCreate = { calls += "create $it" })
    }

    @Test
    fun anInterruptedGenerationCanBeResumedOrDiscardedButNotSilentlyReplaced() {
        show(IncomingUiState.ChooseAction("content://a/1", PendingJob.Interrupted(JobSummary("San A Skript", 2, 5, 12))), fontScale = 2f)
        compose
            .onNodeWithText(
                "Es gibt eine unterbrochene Erstellung („San A Skript“, 2 von 5 Abschnitten fertig). Es kann immer nur eine Erstellung geben.",
                substring = true,
            ).assertExists()
        compose.onNodeWithText("Deck aus Dokument erstellen").assertDoesNotExist()
        compose.onNodeWithText("Unterbrochene fortsetzen").performScrollTo().performClick()
        compose.onNodeWithText("Unterbrochene verwerfen und neu beginnen").performScrollTo().performClick()
        compose.onNodeWithText("Als Unterlage zu einem Deck hinzufügen").performScrollTo().assertExists()
        assertThat(calls).containsExactly("resume", "ask discard").inOrder()
    }

    @Test
    fun anUnreadableJobGetsAGeneralSentenceAndTheSameWays() {
        show(IncomingUiState.ChooseAction("content://a/1", PendingJob.Unknown))
        compose.onNodeWithText("Möglicherweise gibt es eine unterbrochene Erstellung", substring = true).assertExists()
        compose.onNodeWithText("Unterbrochene verwerfen und neu beginnen").performScrollTo().assertExists()
    }

    @Test
    fun aRunningGenerationCannotBeDiscardedFromHere() {
        show(IncomingUiState.ChooseAction("content://a/1", PendingJob.Interrupted(JobSummary("San A", 2, 5, 12))), generationOpen = true)
        compose.onNodeWithText("Es läuft schon eine Erstellung", substring = true).assertExists()
        compose.onNodeWithText("Unterbrochene verwerfen und neu beginnen").assertDoesNotExist()
        compose.onNodeWithText("Unterbrochene fortsetzen").assertDoesNotExist()
        compose.onNodeWithText("Deck aus Dokument erstellen").assertDoesNotExist()
    }

    @Test
    fun withoutAKeyTheDocumentCanOnlyBeAttached() {
        show(IncomingUiState.ChooseAction("content://a/1", PendingJob.None), generation = GenerationAccess.NEEDS_KEY)
        compose.onNodeWithText("Braucht einen API-Schlüssel", substring = true).assertExists()
        compose.onNodeWithText("Deck aus Dokument erstellen").assertDoesNotExist()
        compose.onNodeWithText("Als Unterlage zu einem Deck hinzufügen").performScrollTo().assertExists()
    }

    @Test
    fun theOnDeviceModelOffersNoGenerationNorAnInterruptedOne() {
        val job = PendingJob.Interrupted(JobSummary("San A", 2, 5, 12))
        show(IncomingUiState.ChooseAction("content://a/1", job), generation = GenerationAccess.NOT_WITH_PROVIDER)
        compose.onNodeWithText("nicht mit dem Modell auf dem Gerät", substring = true).assertExists()
        compose.onNodeWithText("Deck aus Dokument erstellen").assertDoesNotExist()
        compose.onNodeWithText("Unterbrochene fortsetzen").assertDoesNotExist()
    }

    @Test
    fun discardingAsksWithTheDeckListsQuestion() {
        show(IncomingUiState.ConfirmDiscard)
        compose.onNodeWithText("Erstellung verwerfen?").assertIsDisplayed()
        compose.onNodeWithText("Die bisher erstellten Karten", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Verwerfen").performClick()
        compose.onNodeWithText("Abbrechen").performClick()
        assertThat(calls).containsExactly("discard", "cancel discard").inOrder()
    }

    @Test
    fun aFailedDiscardIsExplained() {
        show(IncomingUiState.Problem(IncomingProblem.DISCARD_FAILED))
        compose.onNodeWithText("konnte nicht verworfen werden", substring = true).assertIsDisplayed()
    }

    @Test
    fun theChoiceNamesBothWaysAndCanBeCancelled() {
        show(IncomingUiState.ChooseAction("content://a/1", PendingJob.None), fontScale = 2f)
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
