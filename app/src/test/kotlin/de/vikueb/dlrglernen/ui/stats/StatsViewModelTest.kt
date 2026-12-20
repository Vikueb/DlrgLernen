package de.vikueb.dlrglernen.ui.stats

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.testing.FakeReviewRepository
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.MutableClock
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.time.Ticker
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.Instant

class StatsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-20T09:00:00Z"))
    private val ticker = Ticker { refreshes -> refreshes.onStart { emit(Unit) }.map { clock.instant() } }
    private val reviews = FakeReviewRepository(listOf(StudyItem(card("a"), null)))

    private fun viewModel() = StatsViewModel(reviews, ticker, clock)

    private fun log(at: Instant) = ReviewLog(Rating.GOOD, at, null, null, null)

    @Test
    fun withoutReviewsTheStatisticsAreEmpty() =
        runTest {
            viewModel().state.test {
                assertThat(awaitItem()).isEqualTo(StatsUiState.Empty)
            }
        }

    @Test
    fun summarizesTheLogsOfTheLastThirtyDaysAndTheSchedules() =
        runTest {
            reviews.logs = listOf(log(clock.now - Duration.ofDays(40)), log(clock.now - Duration.ofHours(1)))
            reviews.items.value = listOf(StudyItem(card("a"), state(clock.now - Duration.ofDays(1))), StudyItem(card("b"), null))
            viewModel().state.test {
                val stats = (awaitItem() as StatsUiState.Content).stats
                assertThat(stats.reviewedToday).isEqualTo(1)
                assertThat(stats.history.sumOf { it.count }).isEqualTo(1)
                assertThat(stats.forecast.first().count).isEqualTo(1)
                assertThat(stats.scheduledCards).isEqualTo(1)
            }
        }

    @Test
    fun streakCountsDaysBeyondTheHistoryWindow() =
        runTest {
            reviews.logs = (0L until 40L).map { log(clock.now - Duration.ofDays(it)) }
            viewModel().state.test {
                assertThat((awaitItem() as StatsUiState.Content).stats.streakDays).isEqualTo(40)
            }
        }

    @Test
    fun recountsWhenSchedulesChangeAndOnRefresh() =
        runTest {
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat(awaitItem()).isEqualTo(StatsUiState.Empty)
                reviews.logs = listOf(log(clock.now))
                reviews.items.value = listOf(StudyItem(card("a"), state(clock.now + Duration.ofDays(2))))
                assertThat((awaitItem() as StatsUiState.Content).stats.reviewedToday).isEqualTo(1)

                clock.now += Duration.ofDays(1)
                viewModel.refresh()
                assertThat((awaitItem() as StatsUiState.Content).stats.reviewedToday).isEqualTo(0)
            }
        }

    @Test
    fun failingRepositoryShowsTheErrorAndRetriesOnRefresh() =
        runTest {
            reviews.failLoading = true
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat(awaitItem()).isEqualTo(StatsUiState.LoadFailed)
                reviews.failLoading = false
                viewModel.refresh()
                assertThat(awaitItem()).isEqualTo(StatsUiState.Loading)
                assertThat(awaitItem()).isEqualTo(StatsUiState.Empty)
            }
        }

    private fun state(due: Instant) = ReviewState(ReviewState.Phase.REVIEW, 3.0, 5.0, due, clock.now, 1, 0, 0)
}
