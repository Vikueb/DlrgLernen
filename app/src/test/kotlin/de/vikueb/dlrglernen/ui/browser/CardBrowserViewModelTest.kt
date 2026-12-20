package de.vikueb.dlrglernen.ui.browser

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.browse.CardFilter
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.testing.FakeChatRepository
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeReviewRepository
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.MutableClock
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.browser.CardBrowserUiState.Content
import de.vikueb.dlrglernen.ui.format.Interval
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class CardBrowserViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val clock = MutableClock(Instant.parse("2026-12-20T09:00:00Z"))
    private val flag = ContentFlag(ContentFlag.Severity.WARNING, "Leitlinie geändert", Provenance.AUTHOR)
    private val breathing = card("a", QuestionAnswer("Was tun?", "Atemspende")).copy(tags = listOf("HLW"), contentFlags = listOf(flag))
    private val shock = card("b", QuestionAnswer("Schock?", "Beine hoch")).copy(tags = listOf("Schock"))
    private val learned = ReviewState(ReviewState.Phase.REVIEW, 3.0, 5.0, clock.now + Duration.ofDays(3), clock.now, 2, 1, 0)
    private val decks = FakeDeckRepository(DeckSummary(FakeReviewRepository.DECK_ID, "San A", "", Deck.Origin.BUNDLED, 1, 2))
    private val reviews = FakeReviewRepository(listOf(StudyItem(breathing, null), StudyItem(shock, learned)))
    private val chats = FakeChatRepository()

    private fun viewModel(deckId: String = FakeReviewRepository.DECK_ID.value) =
        CardBrowserViewModel(
            deckId,
            decks,
            reviews,
            chats,
            clock,
            main.dispatcher,
        )

    @Test
    fun listsTheDeckWithTagsStatusAndFlags() =
        runTest(main.dispatcher) {
            viewModel().state.test {
                assertThat(awaitItem()).isEqualTo(CardBrowserUiState.Loading)
                val content = awaitItem() as Content
                assertThat(content.deckTitle).isEqualTo("San A")
                assertThat(content.tags).containsExactly("HLW", "Schock").inOrder()
                assertThat(content.totalCards).isEqualTo(2)
                assertThat(content.cards)
                    .containsExactly(
                        CardRow(breathing.id, "Was tun?", multipleChoice = false, CardStatus.New, ContentFlag.Severity.WARNING),
                        CardRow(shock.id, "Schock?", multipleChoice = false, CardStatus.Scheduled(Interval.Days(3)), null),
                    ).inOrder()
            }
        }

    @Test
    fun marksCardsWithAChat() =
        runTest(main.dispatcher) {
            viewModel().state.test {
                skipItems(2)
                chats.put(FakeReviewRepository.DECK_ID, shock.id, ChatMessage(ChatMessage.Role.USER, "Frage?", Instant.EPOCH))
                runCurrent()
                val rows = (expectMostRecentItem() as Content).cards
                assertThat(rows.map { it.id to it.hasChat }).containsExactly(breathing.id to false, shock.id to true).inOrder()
            }
        }

    @Test
    fun searchIsDebouncedButTheFieldUpdatesRightAway() =
        runTest(main.dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test {
                skipItems(2)
                viewModel.search("atem")
                viewModel.search("atemspende")
                assertThat(viewModel.query).isEqualTo("atemspende")
                runCurrent()
                expectNoEvents()

                advanceTimeBy(301)
                val settled = awaitItem() as Content
                assertThat(settled.filter.query).isEqualTo("atemspende")
                assertThat(settled.cards.map { it.id }).containsExactly(breathing.id)
                expectNoEvents()
            }
        }

    @Test
    fun searchIsLimitedToAHundredCharacters() =
        runTest(main.dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test {
                skipItems(2)
                viewModel.search("x".repeat(150))
                assertThat(viewModel.query).hasLength(100)
                advanceTimeBy(301)
                assertThat((expectMostRecentItem() as Content).filter.query).hasLength(100)
            }
        }

    @Test
    fun chipsFilterRightAwayAndResetClearsEverything() =
        runTest(main.dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test {
                skipItems(2)
                viewModel.toggleFlagged()
                runCurrent()
                assertThat((expectMostRecentItem() as Content).cards.map { it.id }).containsExactly(breathing.id)

                viewModel.toggleFlagged()
                viewModel.toggleTag("Schock")
                runCurrent()
                val bySchock = expectMostRecentItem() as Content
                assertThat(bySchock.filter).isEqualTo(CardFilter(tags = setOf("Schock")))
                assertThat(bySchock.cards.map { it.id }).containsExactly(shock.id)

                viewModel.toggleTag("Schock")
                viewModel.toggleTag("HLW")
                viewModel.search("nichts")
                advanceTimeBy(301)
                assertThat((expectMostRecentItem() as Content).cards).isEmpty()

                viewModel.resetFilters()
                runCurrent()
                val reset = expectMostRecentItem() as Content
                assertThat(reset.filter).isEqualTo(CardFilter())
                assertThat(viewModel.query).isEmpty()
                assertThat(reset.cards).hasSize(2)
            }
        }

    @Test
    fun dueCardsAreMarkedDue() =
        runTest(main.dispatcher) {
            clock.now += Duration.ofDays(4)
            viewModel().state.test {
                skipItems(1)
                assertThat((awaitItem() as Content).cards[1].status).isEqualTo(CardStatus.Due)
            }
        }

    @Test
    fun unknownDeckIsNotFound() =
        runTest(main.dispatcher) {
            listOf("other", "../other").forEach { id ->
                viewModel(id).state.test {
                    skipItems(1)
                    assertThat(awaitItem()).isEqualTo(CardBrowserUiState.NotFound)
                }
            }
        }

    @Test
    fun failingRepositoryShowsTheErrorAndRetries() =
        runTest(main.dispatcher) {
            decks.failing = true
            val viewModel = viewModel()
            viewModel.state.test {
                skipItems(1)
                assertThat(awaitItem()).isEqualTo(CardBrowserUiState.LoadFailed)
                decks.failing = false
                viewModel.retry()
                assertThat(awaitItem()).isEqualTo(CardBrowserUiState.Loading)
                assertThat(awaitItem()).isInstanceOf(Content::class.java)
            }
        }
}
