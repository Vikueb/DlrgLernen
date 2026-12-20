package de.vikueb.dlrglernen.domain.session

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.bundled.FakeDeckRepository
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.model.ReviewState.Phase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class ObserveDeckOverviewsTest {
    private val now = Instant.parse("2026-12-19T08:00:00Z")
    private val berlin = ZoneId.of("Europe/Berlin")
    private val sanA = Deck(DeckId("san-a"), "San A", "", 1, Deck.Origin.BUNDLED, emptyList())
    private val empty = sanA.copy(id = DeckId("leer"), title = "Leer")
    private val reviews = FakeReviewRepository()
    private val overviews = ObserveDeckOverviews(FakeDeckRepository(sanA, empty), reviews, berlin)

    private fun state(
        phase: Phase,
        due: Instant,
    ) = ReviewState(phase, 3.0, 5.0, due, now - Duration.ofDays(3), 1, 0, 0)

    @Test
    fun countsWhatCanBeStudiedTodayLikeTheSession() =
        runTest {
            val later = now + Duration.ofDays(2)
            reviews.schedules.value =
                mapOf(
                    sanA.id to
                        List(25) { null } +
                        listOf(
                            state(Phase.REVIEW, now - Duration.ofHours(1)),
                            state(Phase.REVIEW, later),
                            state(Phase.LEARNING, now + Duration.ofMinutes(10)),
                        ),
                )

            assertThat(overviews(flowOf(now)).first())
                .containsExactly(
                    DeckOverview(
                        DeckSummary(empty.id, "Leer", "", Deck.Origin.BUNDLED, 1, 0),
                        dueToday = 0,
                        newToday = 0,
                        nextDue = null,
                        seenCount = 0,
                    ),
                    DeckOverview(
                        DeckSummary(sanA.id, "San A", "", Deck.Origin.BUNDLED, 1, 0),
                        dueToday = 2,
                        newToday = 20,
                        // 5 new cards are left for tomorrow, before the review in 2 days.
                        nextDue = Instant.parse("2026-12-19T23:00:00Z"),
                        seenCount = 3,
                    ),
                )
        }

    @Test
    fun subtractsWhatWasStudiedSinceLocalMidnight() =
        runTest {
            reviews.schedules.value = mapOf(sanA.id to List(25) { null } + state(Phase.REVIEW, now))
            reviews.studied[sanA.id] = DailyCounts(newCards = 15, reviews = 200)

            val overview = overviews(flowOf(now)).first().sanA()

            assertThat(overview.newToday).isEqualTo(5)
            assertThat(overview.dueToday).isEqualTo(0)
            assertThat(reviews.studiedSinceCalls).contains(Instant.parse("2026-12-18T23:00:00Z"))
            // The review left over by the cap is due at the next local midnight.
            assertThat(overview.nextDue).isEqualTo(Instant.parse("2026-12-19T23:00:00Z"))
        }

    @Test
    fun recountsWhenTheTickerOrTheSchedulesChange() =
        runTest {
            val ticker = MutableStateFlow(now)
            reviews.schedules.value = mapOf(sanA.id to listOf(state(Phase.REVIEW, now + Duration.ofHours(1))))

            overviews(ticker).test {
                assertThat(awaitItem().sanA().dueToday).isEqualTo(0)
                ticker.value = now + Duration.ofHours(2)
                assertThat(awaitItem().sanA().dueToday).isEqualTo(1)
                reviews.schedules.value = mapOf(sanA.id to listOf(null))
                assertThat(awaitItem().sanA().newToday).isEqualTo(1)
            }
        }

    private fun List<DeckOverview>.sanA() = single { it.summary.id == sanA.id }
}
