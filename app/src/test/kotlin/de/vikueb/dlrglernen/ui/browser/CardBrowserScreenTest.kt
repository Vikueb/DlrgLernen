package de.vikueb.dlrglernen.ui.browser

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.browse.CardFilter
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag.Severity
import de.vikueb.dlrglernen.ui.browser.CardBrowserUiState.Content
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CardBrowserScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val rows =
        listOf(
            CardRow(CardId("a"), "Was tun bei Atemstillstand?", multipleChoice = false, CardStatus.New, Severity.WARNING),
            CardRow(CardId("b"), "Notruf?", multipleChoice = true, CardStatus.Scheduled(Interval.Days(3)), Severity.INFO),
            CardRow(CardId("c"), "Schocklage?", multipleChoice = false, CardStatus.Due, null, hasChat = true),
        )
    private val content = Content("San A", listOf("HLW", "Schock"), CardFilter(), rows, totalCards = 3)

    private val actions = RecordingActions()
    private val opened = mutableListOf<CardId>()
    private var backs = 0

    private fun show(
        state: CardBrowserUiState,
        fontScale: Float = 1f,
        query: String = "",
    ) = compose.setThemed(fontScale) { CardBrowserScreen(state, query, actions, onOpen = { opened += it }, onBack = { backs++ }) }

    @Test
    fun listsCardsWithTypeStatusFlagsAndCount() {
        show(content)
        compose.onNodeWithText("Karten").assertIsDisplayed()
        compose.onNodeWithText("San A").assertIsDisplayed()
        compose.onNodeWithText("3 Karten").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        compose.onNodeWithText("Frage/Antwort · Neu").assertIsDisplayed()
        compose.onNodeWithText("Multiple Choice · Nächste Wiederholung in 3 T.").assertIsDisplayed()
        compose.onNodeWithText("Frage/Antwort · Fällig").assertIsDisplayed()
        compose
            .onNode(
                hasText("Was tun bei Atemstillstand?"),
            ).assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Wichtiger Hinweis")))
        compose.onNode(hasText("Notruf?")).assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Hinweis")))
    }

    @Test
    fun cardsWithAChatAreMarked() {
        show(content)
        compose.onNode(hasText("Schocklage?") and hasContentDescription("Chat vorhanden")).assertExists()
        compose.onNode(hasText("Notruf?") and hasContentDescription("Chat vorhanden")).assertDoesNotExist()
    }

    @Test
    fun countMatchesTheListedCards() {
        show(content.copy(cards = rows.take(1), filter = CardFilter(flaggedOnly = true)))
        compose.onNodeWithText("1 Karte").assertIsDisplayed()
    }

    @Test
    fun clickingARowOpensTheCard() {
        show(content)
        compose
            .onNode(hasText("Notruf?") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher("open label") { it.config[SemanticsActions.OnClick].label == "Karte öffnen" })
        compose.onNodeWithText("Notruf?").performClick()
        assertThat(opened).containsExactly(CardId("b"))
    }

    @Test
    fun searchFieldReportsInput() {
        show(content)
        compose.onNodeWithContentDescription("Suche löschen").assertDoesNotExist()
        compose.onNodeWithText("Karten durchsuchen").performTextInput("atem")
        assertThat(actions.calls).containsExactly("search atem")
    }

    @Test
    fun clearButtonEmptiesTheSearch() {
        show(content, query = "atem")
        compose.onNodeWithText("atem").assertIsDisplayed()
        compose.onNodeWithContentDescription("Suche löschen").performClick()
        assertThat(actions.calls).containsExactly("search ")
    }

    @Test
    fun chipsShowTheirSelectionAndToggle() {
        show(content.copy(filter = CardFilter(flaggedOnly = true, tags = setOf("Schock"))))
        compose.onNodeWithText("Mit Hinweis").assertIsSelected().performClick()
        compose.onNodeWithText("HLW").assertIsNotSelected().performClick()
        compose.onNodeWithText("Schock").assertIsSelected()
        assertThat(actions.calls).containsExactly("flagged", "tag HLW").inOrder()
    }

    @Test
    fun noMatchesOffersToResetTheFilters() {
        show(content.copy(filter = CardFilter("xyz"), cards = emptyList()))
        compose.onNodeWithText("Keine Treffer").assertIsDisplayed()
        compose.onNodeWithText("Ändere den Suchbegriff oder die Filter.").assertIsDisplayed()
        compose.onNodeWithText("Filter zurücksetzen").performClick()
        assertThat(actions.calls).containsExactly("reset")
    }

    @Test
    fun emptyDeckSaysSo() {
        show(content.copy(tags = emptyList(), cards = emptyList(), totalCards = 0))
        compose.onNodeWithText("Keine Karten").assertIsDisplayed()
        compose.onNodeWithText("Karten durchsuchen").assertDoesNotExist()
    }

    @Test
    fun loadingAndErrorStates() {
        show(CardBrowserUiState.Loading)
        compose.onNodeWithText("Karten werden geladen …").assertIsDisplayed()
    }

    @Test
    fun errorOffersARetry() {
        show(CardBrowserUiState.LoadFailed)
        compose.onNodeWithText("Karten konnten nicht geladen werden").assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performClick()
        assertThat(actions.calls).containsExactly("retry")
    }

    @Test
    fun unknownDeckIsReported() {
        show(CardBrowserUiState.NotFound)
        compose.onNodeWithText("Deck nicht gefunden").assertIsDisplayed()
    }

    @Test
    fun doubleFontSizeStillReachesTheCards() {
        show(content, fontScale = 2f)
        compose.onNodeWithText("Schocklage?").performScrollTo().performClick()
        assertThat(opened).containsExactly(CardId("c"))
    }

    private class RecordingActions : CardBrowserActions {
        val calls = mutableListOf<String>()

        override fun search(text: String) {
            calls += "search $text"
        }

        override fun toggleFlagged() {
            calls += "flagged"
        }

        override fun toggleTag(tag: String) {
            calls += "tag $tag"
        }

        override fun resetFilters() {
            calls += "reset"
        }

        override fun retry() {
            calls += "retry"
        }
    }
}
