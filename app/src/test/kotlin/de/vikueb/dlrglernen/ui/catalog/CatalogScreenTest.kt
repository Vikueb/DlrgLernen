package de.vikueb.dlrglernen.ui.catalog

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.bundled.CatalogDeck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalogScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val sanA =
        CatalogDeck(
            DeckId("san-a"),
            "Sanitätsausbildung A",
            "Auf Grundlage der Teilnehmerunterlage, 3. Auflage 2021.",
            DeckCategory.SANITAETSWESEN,
            434,
            125,
        )
    private val rs =
        CatalogDeck(DeckId("rs-silber"), "Rettungsschwimmen Silber", "Silber-Abzeichen.", DeckCategory.RETTUNGSSCHWIMMEN, 120, 0)
    private val calls = mutableListOf<String>()
    private val actions =
        object : CatalogActions {
            override fun add(id: DeckId) {
                calls += "add ${id.value}"
            }

            override fun messageShown() {
                calls += "shown"
            }

            override fun retry() {
                calls += "retry"
            }
        }

    private fun show(
        state: CatalogUiState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) { CatalogScreen(state, actions, onBack = { calls += "back" }) }

    @Test
    fun eachDeckShowsWhatItIsAndCanBeAdded() {
        show(CatalogUiState.Content(listOf(CatalogItem(rs, added = false), CatalogItem(sanA, added = true))), fontScale = 2f)
        compose.onNodeWithText("Decks entdecken").assertIsDisplayed()
        compose.onNodeWithText("Rettungsschwimmen Silber").assertIsDisplayed()
        compose.onNodeWithText("Rettungsschwimmen · 120 Karten").assertExists()
        compose.onNodeWithText("Sanitätswesen · 434 Karten, davon 125 Multiple Choice").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Auf Grundlage der Teilnehmerunterlage, 3. Auflage 2021.").assertExists()

        compose.onNodeWithContentDescription("Hinzufügen: Rettungsschwimmen Silber").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Hinzugefügt: Sanitätsausbildung A").performScrollTo().assert(hasClickAction().not())
        assertThat(calls).containsExactly("add rs-silber")
    }

    @Test
    fun theResultIsShownOnce() {
        show(CatalogUiState.Content(listOf(CatalogItem(rs, added = true)), message = CatalogMessage.Added("Rettungsschwimmen Silber")))
        compose.onNodeWithText("„Rettungsschwimmen Silber“ hinzugefügt", substring = true).assertIsDisplayed()
        assertThat(calls).contains("shown")
    }

    @Test
    fun anUnreadableCatalogOffersARetry() {
        show(CatalogUiState.LoadFailed)
        compose.onNodeWithText("Erneut versuchen").performClick()
        assertThat(calls).containsExactly("retry")
    }

    @Test
    fun backLeaves() {
        show(CatalogUiState.Loading)
        compose.onNodeWithContentDescription("Zurück").performClick()
        assertThat(calls).containsExactly("back")
    }
}
