package de.vikueb.dlrglernen.ui.decks

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.ui.format.NextDue
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DecksScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val sanA =
        DeckItem(
            DeckId("san-a"),
            "San A",
            "Sanitätslehrgang A",
            3,
            20,
            10,
            120,
            NextDue.InMinutes(45),
            DeckCategory.SANITAETSWESEN,
            Deck.Origin.BUNDLED,
        )
    private val studied = mutableListOf<DeckId>()
    private val browsed = mutableListOf<DeckId>()
    private var acknowledged = 0
    private var retried = 0
    private var openedKeySettings = 0
    private var importedFiles = 0
    private val shownMessages = mutableListOf<DeckMessage>()

    private fun show(
        state: DecksUiState,
        fontScale: Float = 1f,
        message: DeckMessage? = null,
    ) = compose.setThemed(fontScale) {
        DecksScreen(
            state,
            onStudy = { studied += it },
            onBrowse = { browsed += it },
            onAcknowledgeKeyLoss = { acknowledged++ },
            onRetry = { retried++ },
            onOpenApiKey = { openedKeySettings++ },
            onImportFile = { importedFiles++ },
            message = message,
            onMessageShown = { shownMessages += it },
        )
    }

    @Test
    fun settingUpShowsProgressAndNoDecks() {
        show(DecksUiState.SettingUp)
        compose.onNodeWithText("Decks werden eingerichtet …").assertIsDisplayed()
        compose.onNodeWithText("Lernen").assertDoesNotExist()
    }

    @Test
    fun failedSyncWithoutDecksShowsTheError() {
        show(DecksUiState.Failed)
        compose.onNodeWithText("Decks konnten nicht geladen werden").assertIsDisplayed()
    }

    @Test
    fun unreadableDeckListOffersARetry() {
        show(DecksUiState.LoadFailed)
        compose.onNodeWithText("Decks konnten nicht angezeigt werden").assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performClick()
        assertThat(retried).isEqualTo(1)
    }

    @Test
    fun noDecksShowsTheEmptyStateWithTheAddAction() {
        show(DecksUiState.Empty)
        compose.onNodeWithText("Noch keine Decks").assertIsDisplayed()
        compose.onAllNodesWithText("Deck hinzufügen")[0].performClick()
        compose.onNodeWithText("Deck-Datei importieren").assertIsDisplayed()
    }

    @Test
    fun addingADeckOffersTheFileImport() {
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithText("Deck hinzufügen", useUnmergedTree = true).performClick()
        compose.onNodeWithText("JSON-Datei, z. B. ein Export von dir oder einer anderen Person").assertIsDisplayed()

        compose.onNodeWithText("Deck-Datei importieren").performClick()

        assertThat(importedFiles).isEqualTo(1)
        compose.onNodeWithText("Deck-Datei importieren").assertDoesNotExist()
    }

    @Test
    fun aMessageIsShownOnceAsASnackbar() {
        val message = DeckMessage.Imported("Eigenes Deck")
        show(DecksUiState.Content(listOf(sanA)), message = message)
        compose.onNodeWithText("„Eigenes Deck“ importiert").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(10_000)
        compose.waitForIdle()
        assertThat(shownMessages).containsExactly(message)
    }

    @Test
    fun deckShowsCountsProgressAndActions() {
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithText("San A").assertIsDisplayed()
        compose.onNodeWithText("Sanitätswesen").assertIsDisplayed()
        compose.onNodeWithText("3 fällig · 20 neu").assertIsDisplayed()
        compose.onNodeWithText("10 von 120 Karten gelernt").assertIsDisplayed()

        compose.onNodeWithText("Lernen").assertIsEnabled().performClick()
        compose.onNodeWithText("Karten").performClick()
        assertThat(studied).containsExactly(sanA.id)
        assertThat(browsed).containsExactly(sanA.id)
    }

    @Test
    fun deckWithNothingToStudyShowsWhenTheNextCardIsDue() {
        show(DecksUiState.Content(listOf(sanA.copy(due = 0, new = 0))))
        compose.onNodeWithText("Für heute erledigt\nNächste Karte in 45 min").assertIsDisplayed()
        compose.onNodeWithText("Lernen").assertIsNotEnabled()
    }

    @Test
    fun deckWithoutCardsHasNoProgressAndDisabledActions() {
        show(DecksUiState.Content(listOf(sanA.copy(due = 0, new = 0, seen = 0, cardCount = 0))))
        compose.onNodeWithText("Keine Karten").assertIsDisplayed()
        compose.onNodeWithText("Lernen").assertIsNotEnabled()
        compose.onNodeWithText("Karten").assertIsNotEnabled()
    }

    @Test
    fun databaseKeyLossIsExplainedUntilAcknowledged() {
        show(DecksUiState.Content(listOf(sanA), keyLosses = setOf(KeyLoss.DATABASE)))
        compose.onNodeWithText("Daten wurden zurückgesetzt").assertIsDisplayed()
        compose.onNodeWithText("Der Schlüssel deiner verschlüsselten Daten", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Dein gespeicherter API-Schlüssel", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Zu den Einstellungen").assertDoesNotExist()

        compose.onNodeWithText("Verstanden").performClick()
        assertThat(acknowledged).isEqualTo(1)
    }

    @Test
    fun apiKeyLossLeadsToTheKeySettings() {
        show(DecksUiState.Content(listOf(sanA), keyLosses = setOf(KeyLoss.KEYSET)))
        compose.onNodeWithText("Dein gespeicherter API-Schlüssel", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Zu den Einstellungen").performClick()
        assertThat(openedKeySettings).isEqualTo(1)
    }

    @Test
    fun syncProblemsAreShownBesideTheDecks() {
        show(DecksUiState.Content(listOf(sanA), syncing = true, syncPartiallyFailed = true))
        compose.onNodeWithContentDescription("Decks werden aktualisiert").assertExists()
        compose.onNodeWithText("Einige mitgelieferte Decks konnten nicht aktualisiert werden.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("San A").assertIsDisplayed()
    }

    @Test
    fun disclaimerIsTheLastItem() {
        show(DecksUiState.Content(listOf(sanA, sanA.copy(id = DeckId("b")), sanA.copy(id = DeckId("c")))))
        val disclaimer = "Ersetzt keine Ausbildung. Im Notfall 112."
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(disclaimer))
        compose.onNodeWithText(disclaimer).assertIsDisplayed()
    }

    @Test
    fun studyIsReachableWithDoubleFontSize() {
        show(DecksUiState.Content(listOf(sanA)), fontScale = 2f)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Lernen"))
        compose.onNodeWithText("Lernen").assertIsDisplayed()
    }
}
