package de.vikueb.dlrglernen.ui.decks

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import dagger.Lazy
import de.vikueb.dlrglernen.data.bundled.BundledDeckSync
import de.vikueb.dlrglernen.domain.bundled.SyncBundledDecks
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.session.DailyCounts
import de.vikueb.dlrglernen.domain.session.ObserveDeckOverviews
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeKeyLossSignal
import de.vikueb.dlrglernen.testing.FakeReviewRepository
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.MutableClock
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.time.Ticker
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class DecksViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-20T09:00:00Z"))
    private val decks = FakeDeckRepository()
    private val reviews = FakeReviewRepository(listOf(StudyItem(card("a"), null)))
    private val keyLoss = FakeKeyLossSignal(KeyLoss.KEYSET)
    private val messages = DeckMessages()
    private val ticker = Ticker { refreshes -> refreshes.onStart { emit(Unit) }.map { clock.instant() } }

    private fun viewModel() =
        DecksViewModel(
            ObserveDeckOverviews(decks, reviews, clock.zone),
            ticker,
            BundledDeckSync(Lazy<SyncBundledDecks> { error("not started") }, TestScope()),
            { keyLoss },
            main.dispatcher,
            clock,
            messages,
        )

    @Test
    fun showsSettingUpUntilDecksArrive() =
        runTest {
            viewModel().state.test {
                assertThat(awaitItem()).isEqualTo(DecksUiState.SettingUp)
                decks.summaries.value = listOf(summary())
                val content = awaitItem() as DecksUiState.Content
                assertThat(content.decks.single().new).isEqualTo(1)
                assertThat(content.keyLosses).containsExactly(KeyLoss.KEYSET)
                assertThat(content.syncing).isTrue()
            }
        }

    @Test
    fun passesMessagesOnUntilShown() {
        val viewModel = viewModel()
        val deleted = DeckMessage.Deleted
        messages.post(deleted)
        assertThat(viewModel.message.value).isEqualTo(deleted)
        viewModel.messageShown(deleted)
        assertThat(viewModel.message.value).isNull()
    }

    @Test
    fun acknowledgingHidesTheKeyLoss() =
        runTest {
            decks.summaries.value = listOf(summary())
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat((awaitItem() as DecksUiState.Content).keyLosses).isNotEmpty()
                viewModel.acknowledgeKeyLoss()
                assertThat((awaitItem() as DecksUiState.Content).keyLosses).isEmpty()
            }
        }

    @Test
    fun refreshRecountsWithTheCurrentTime() =
        runTest {
            decks.summaries.value = listOf(summary())
            reviews.studied = DailyCounts(newCards = 20)
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat((awaitItem() as DecksUiState.Content).decks.single().canStudy).isFalse()
                reviews.studied = DailyCounts()
                clock.now = clock.now.plusSeconds(86_400)
                viewModel.refresh()
                assertThat((awaitItem() as DecksUiState.Content).decks.single().canStudy).isTrue()
            }
        }

    @Test
    fun failingDeckListShowsTheErrorAndRecoversOnRefresh() =
        runTest {
            decks.failing = true
            decks.summaries.value = listOf(summary())
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat(awaitItem()).isEqualTo(DecksUiState.LoadFailed)
                viewModel.refresh()
                assertThat(awaitItem()).isEqualTo(DecksUiState.SettingUp)
                assertThat(awaitItem()).isEqualTo(DecksUiState.LoadFailed)
                decks.failing = false
                viewModel.refresh()
                assertThat(awaitItem()).isEqualTo(DecksUiState.SettingUp)
                assertThat(awaitItem()).isInstanceOf(DecksUiState.Content::class.java)
            }
        }

    @Test
    fun unreadableKeyLossSignalStillShowsTheDecks() =
        runTest {
            decks.summaries.value = listOf(summary())
            val viewModel =
                DecksViewModel(
                    ObserveDeckOverviews(decks, reviews, clock.zone),
                    ticker,
                    BundledDeckSync(Lazy<SyncBundledDecks> { error("not started") }, TestScope()),
                    { error("keystore unavailable") },
                    main.dispatcher,
                    clock,
                    messages,
                )
            viewModel.state.test {
                assertThat((awaitItem() as DecksUiState.Content).keyLosses).isEmpty()
            }
        }

    private fun summary() = DeckSummary(FakeReviewRepository.DECK_ID, "San A", "", Deck.Origin.BUNDLED, 1, 1)
}
