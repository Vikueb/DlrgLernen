package de.vikueb.dlrglernen.domain.repository

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DeckRepositoryTest {
    private val sanA = DeckSummary(DeckId("san-a"), "San A", "", Deck.Origin.BUNDLED, 1, 3)
    private val decks = mockk<DeckRepository> { every { observeSummaries() } returns flowOf(listOf(sanA)) }

    @Test
    fun findsTheSummaryOfAStoredDeck() =
        runTest {
            assertThat(decks.summary(sanA.id)).isEqualTo(sanA)
            assertThat(decks.summary(DeckId("weg"))).isNull()
            assertThat(decks.summary(null)).isNull()
        }
}
