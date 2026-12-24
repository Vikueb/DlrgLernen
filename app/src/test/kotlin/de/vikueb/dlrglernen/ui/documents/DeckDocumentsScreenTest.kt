package de.vikueb.dlrglernen.ui.documents

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.document.SourceKind
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import de.vikueb.dlrglernen.ui.generate.SourceProblem
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class DeckDocumentsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val added = Instant.parse("2026-12-20T12:00:00Z")
    private val handbook = SourceDocumentInfo(4, "Teilnehmerunterlage San A", SourceKind.PDF, 82, 169_000, added)
    private val notes = SourceDocumentInfo(5, "Notizen.md", SourceKind.TEXT, null, 3_456, added)
    private val calls = mutableListOf<String>()
    private val actions =
        object : DeckDocumentsActions {
            override fun add(uri: String) = error("the screen adds through the document picker")

            override fun remove(documentId: Long) {
                calls += "remove $documentId"
            }

            override fun messageShown() {
                calls += "shown"
            }

            override fun retry() {
                calls += "retry"
            }
        }

    private fun content(
        vararg documents: SourceDocumentInfo,
        full: Boolean = false,
        adding: Boolean = false,
        message: DeckMessage? = null,
    ) = DeckDocumentsUiState.Content("San A", documents.toList(), full, adding, message)

    private fun show(
        state: DeckDocumentsUiState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) {
        DeckDocumentsScreen(state, actions, onAdd = { calls += "pick" }, onBack = { calls += "back" })
    }

    @Test
    fun eachDocumentShowsWhatItIsAndWhenItWasAdded() {
        show(content(handbook, notes), fontScale = 2f)
        compose.onNodeWithText("Unterlagen").assertIsDisplayed()
        compose.onNodeWithText("San A").assertIsDisplayed()
        compose.onNodeWithText("Teilnehmerunterlage San A").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("PDF · 82 Seiten · hinzugefügt am 20.12.2026").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Text · 3.456 Zeichen · hinzugefügt am 20.12.2026").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Unterlage hinzufügen").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Zurück").performClick()
        assertThat(calls).containsExactly("pick", "back").inOrder()
    }

    @Test
    fun removingAsksFirst() {
        show(content(handbook, notes))
        compose.onNodeWithContentDescription("„Teilnehmerunterlage San A“ entfernen").performClick()
        assertThat(calls).isEmpty()
        compose.onNodeWithText("„Teilnehmerunterlage San A“ entfernen?").assertIsDisplayed()
        compose.onNodeWithText("Auszüge, die schon in Chats stehen, bleiben dort", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("Entfernen").onLast().performClick()
        assertThat(calls).containsExactly("remove 4")
    }

    @Test
    fun cancellingTheRemovalKeepsTheDocument() {
        show(content(handbook))
        compose.onNodeWithContentDescription("„Teilnehmerunterlage San A“ entfernen").performClick()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.onNodeWithText("„Teilnehmerunterlage San A“ entfernen?").assertDoesNotExist()
        assertThat(calls).isEmpty()
    }

    @Test
    fun aFullDeckSaysSoInsteadOfOfferingAnotherDocument() {
        show(content(handbook, notes, full = true))
        compose.onNodeWithText("Höchstens 5 Unterlagen je Deck", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Unterlage hinzufügen").assertDoesNotExist()
    }

    @Test
    fun withoutDocumentsItExplainsWhatTheyAreFor() {
        show(content())
        compose.onNodeWithText("Noch keine Unterlage", substring = true).assertIsDisplayed()
        compose.onNodeWithText("„Passende Stellen“", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Unterlage hinzufügen").performScrollTo().performClick()
        assertThat(calls).containsExactly("pick")
    }

    @Test
    fun whileADocumentIsAddedItShowsAndNoSecondOneStarts() {
        show(content(handbook, adding = true))
        compose.onNodeWithText("Unterlage wird hinzugefügt …").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Unterlage hinzufügen").assertDoesNotExist()
    }

    @Test
    fun theResultIsShownOnce() {
        show(content(handbook, message = DeckMessage.DocumentAdded(AttachResult.ATTACHED)))
        compose.onNodeWithText("Unterlage hinzugefügt", substring = true).assertIsDisplayed()
        assertThat(calls).containsExactly("shown")
    }

    @Test
    fun anUnusableDocumentIsExplained() {
        show(content(message = DeckMessage.DocumentUnusable(SourceProblem.ENCRYPTED)))
        compose.onNodeWithText("Die PDF ist passwortgeschützt.").assertIsDisplayed()
    }

    @Test
    fun aMissingDeckOrUnreadableListIsExplained() {
        show(DeckDocumentsUiState.Missing)
        compose.onNodeWithText("Deck nicht gefunden").assertIsDisplayed()
    }

    @Test
    fun anUnreadableListOffersARetry() {
        show(DeckDocumentsUiState.LoadFailed)
        compose.onNodeWithText("Erneut versuchen").performClick()
        assertThat(calls).containsExactly("retry")
    }
}
