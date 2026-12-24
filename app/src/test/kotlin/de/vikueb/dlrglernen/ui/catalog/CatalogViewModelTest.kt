package de.vikueb.dlrglernen.ui.catalog

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.bundled.AddCatalogDeck
import de.vikueb.dlrglernen.domain.bundled.CatalogDeck
import de.vikueb.dlrglernen.domain.bundled.DeckCatalog
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.card
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class CatalogViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val sanA =
        CatalogDeck(DeckId("san-a"), "Sanitätsausbildung A", "Teilnehmerunterlage, 3. Auflage", DeckCategory.SANITAETSWESEN, 434, 125)
    private val rs = CatalogDeck(DeckId("rs-silber"), "Rettungsschwimmen Silber", "", DeckCategory.RETTUNGSSCHWIMMEN, 120, 40)
    private var failing = false
    private val catalog =
        object : DeckCatalog {
            override suspend fun entries(): List<CatalogDeck> {
                if (failing) throw IOException("assets")
                return listOf(rs, sanA)
            }

            override suspend fun deck(id: DeckId) =
                listOf(
                    rs,
                    sanA,
                ).find { it.id == id }?.let { ImportedDeck(it.id, it.title, it.description, 1, listOf(card("1")), it.category) }
        }
    private val decks = FakeDeckRepository(DeckSummary(DeckId("san-a"), "Sanitätsausbildung A", "", Deck.Origin.BUNDLED, 3, 434))

    private fun viewModel() = CatalogViewModel(catalog, AddCatalogDeck(catalog, decks), decks)

    @Test
    fun listsTheCatalogAndWhatIsAlreadyAdded() {
        val content = viewModel().state.value as CatalogUiState.Content
        assertThat(content.items).containsExactly(CatalogItem(rs, added = false), CatalogItem(sanA, added = true)).inOrder()
    }

    @Test
    fun addingADeckMarksItAddedAndSaysSo() {
        val viewModel = viewModel()
        viewModel.add(rs.id)
        val content = viewModel.state.value as CatalogUiState.Content
        assertThat(content.items.first()).isEqualTo(CatalogItem(rs, added = true))
        assertThat(content.message).isEqualTo(CatalogMessage.Added("Rettungsschwimmen Silber"))
        assertThat(decks.decks[rs.id]?.origin).isEqualTo(Deck.Origin.BUNDLED)

        viewModel.messageShown()
        assertThat((viewModel.state.value as CatalogUiState.Content).message).isNull()
    }

    @Test
    fun anOwnDeckWithTheSameIdIsReported() {
        decks.store(Deck(rs.id, "Meins", "", 1, Deck.Origin.USER, listOf(card("1"))))
        val viewModel = viewModel()
        viewModel.add(rs.id)
        assertThat((viewModel.state.value as CatalogUiState.Content).message).isEqualTo(CatalogMessage.BlockedByOwnDeck)
    }

    @Test
    fun anUnreadableCatalogOffersARetry() {
        failing = true
        val viewModel = viewModel()
        assertThat(viewModel.state.value).isEqualTo(CatalogUiState.LoadFailed)
        failing = false
        viewModel.retry()
        assertThat(viewModel.state.value).isInstanceOf(CatalogUiState.Content::class.java)
    }
}
