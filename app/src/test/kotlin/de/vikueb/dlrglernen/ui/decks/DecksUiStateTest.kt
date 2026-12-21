package de.vikueb.dlrglernen.ui.decks

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.bundled.BundledDeckSync.State
import de.vikueb.dlrglernen.domain.bundled.BundledDeckSyncReport
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.session.DeckOverview
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.ui.format.NextDue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class DecksUiStateTest {
    private val now = Instant.parse("2026-12-20T09:00:00Z")
    private val zone = ZoneId.of("Europe/Berlin")
    private val sanA =
        DeckOverview(
            DeckSummary(DeckId("san-a"), "San A", "Sanitäter", Deck.Origin.BUNDLED, 1, 120, DeckCategory.SANITAETSWESEN),
            dueToday = 3,
            newToday = 20,
            nextDue = now + Duration.ofMinutes(45),
            seenCount = 10,
        )

    private fun state(
        overviews: List<DeckOverview>,
        sync: State,
        losses: Set<KeyLoss> = emptySet(),
    ) = decksUiState(overviews, sync, losses, now, zone)

    @Test
    fun withoutDecksTheSyncStateDecides() {
        assertThat(state(emptyList(), State.Running)).isEqualTo(DecksUiState.SettingUp)
        assertThat(state(emptyList(), State.Failed(IllegalStateException()))).isEqualTo(DecksUiState.Failed)
        assertThat(state(emptyList(), State.Done(BundledDeckSyncReport()))).isEqualTo(DecksUiState.Empty)
    }

    @Test
    fun decksAreListedWithTheirCountsAndNextDue() {
        val content = state(listOf(sanA), State.Done(BundledDeckSyncReport()), setOf(KeyLoss.DATABASE))

        assertThat(content)
            .isEqualTo(
                DecksUiState.Content(
                    decks =
                        listOf(
                            DeckItem(
                                DeckId("san-a"),
                                "San A",
                                "Sanitäter",
                                3,
                                20,
                                10,
                                120,
                                NextDue.InMinutes(45),
                                DeckCategory.SANITAETSWESEN,
                                Deck.Origin.BUNDLED,
                            ),
                        ),
                    keyLosses = setOf(KeyLoss.DATABASE),
                ),
            )
        assertThat((content as DecksUiState.Content).decks.single().canStudy).isTrue()
    }

    @Test
    fun aDeckWithNothingToStudyCannotBeStudied() {
        val done = sanA.copy(dueToday = 0, newToday = 0)
        val item = (state(listOf(done), State.Running) as DecksUiState.Content).decks.single()
        assertThat(item.canStudy).isFalse()
    }

    @Test
    fun syncProblemsAreFlaggedBesideTheDecks() {
        fun content(sync: State) = state(listOf(sanA), sync) as DecksUiState.Content

        assertThat(content(State.Running).syncing).isTrue()
        assertThat(content(State.Running).syncPartiallyFailed).isFalse()
        assertThat(content(State.Done(BundledDeckSyncReport())).syncPartiallyFailed).isFalse()
        assertThat(content(State.Done(BundledDeckSyncReport(failed = listOf(DeckId("x"))))).syncPartiallyFailed).isTrue()
        assertThat(content(State.Done(BundledDeckSyncReport(invalidFiles = listOf("x.json")))).syncPartiallyFailed).isTrue()
        assertThat(content(State.Failed(IllegalStateException())).syncPartiallyFailed).isTrue()
    }

    @Test
    fun decksAreGroupedInTheFixedCategoryOrderWithOtherLast() {
        fun deck(
            id: String,
            category: DeckCategory,
        ) = sanA.copy(summary = sanA.summary.copy(id = DeckId(id), category = category))
        val decks =
            listOf(
                deck("misc", DeckCategory.SONSTIGES),
                deck("san-b", DeckCategory.SANITAETSWESEN),
                deck("swim", DeckCategory.SCHWIMMEN),
                deck("san-a", DeckCategory.SANITAETSWESEN),
            )
        val content = state(decks, State.Done(BundledDeckSyncReport())) as DecksUiState.Content

        assertThat(content.sections.map { it.category })
            .containsExactly(DeckCategory.SCHWIMMEN, DeckCategory.SANITAETSWESEN, DeckCategory.SONSTIGES)
            .inOrder()
        assertThat(content.sections[1].decks.map { it.id.value }).containsExactly("san-b", "san-a").inOrder()
    }
}
