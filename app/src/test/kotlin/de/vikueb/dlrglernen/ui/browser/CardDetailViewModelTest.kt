package de.vikueb.dlrglernen.ui.browser

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.testing.FakeChatRepository
import de.vikueb.dlrglernen.testing.FakeReviewRepository
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.MutableClock
import de.vikueb.dlrglernen.testing.card
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class CardDetailViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    // 23:30 UTC is already the next day in Berlin.
    private val clock = MutableClock(Instant.parse("2026-12-20T09:00:00Z"))
    private val due = Instant.parse("2026-12-24T23:30:00Z")
    private val learned = ReviewState(ReviewState.Phase.REVIEW, 3.0, 5.0, due, clock.now, 4, 1, 0)
    private val reviews = FakeReviewRepository(listOf(StudyItem(card("a"), null), StudyItem(card("b"), learned)))

    private val chats = FakeChatRepository()

    private fun viewModel(cardId: String) = CardDetailViewModel(FakeReviewRepository.DECK_ID.value, cardId, reviews, chats, clock)

    @Test
    fun newCardIsShownAsNew() =
        runTest {
            viewModel("a").state.test {
                assertThat(awaitItem()).isEqualTo(CardDetailUiState.Content(card("a"), LearningState.New))
            }
        }

    @Test
    fun learnedCardShowsItsLocalNextReviewDateAndCounts() =
        runTest {
            viewModel("b").state.test {
                assertThat(awaitItem())
                    .isEqualTo(
                        CardDetailUiState.Content(card("b"), LearningState.Learned(LocalDate.parse("2026-12-25"), reps = 4, lapses = 1)),
                    )
            }
        }

    @Test
    fun countsTheMessagesOfTheCardsChat() =
        runTest {
            viewModel("a").state.test {
                assertThat((awaitItem() as CardDetailUiState.Content).chatMessages).isEqualTo(0)
                chats.put(
                    FakeReviewRepository.DECK_ID,
                    CardId("a"),
                    ChatMessage(ChatMessage.Role.USER, "Frage?", Instant.EPOCH),
                    ChatMessage(ChatMessage.Role.ASSISTANT, "Antwort", Instant.EPOCH),
                )
                assertThat((awaitItem() as CardDetailUiState.Content).chatMessages).isEqualTo(2)
            }
        }

    @Test
    fun anUnreadableChatCountsAsNone() =
        runTest {
            chats.failing = true
            viewModel("a").state.test {
                assertThat((awaitItem() as CardDetailUiState.Content).chatMessages).isEqualTo(0)
            }
        }

    @Test
    fun unknownCardIsNotFound() =
        runTest {
            viewModel("zzz").state.test {
                assertThat(awaitItem()).isEqualTo(CardDetailUiState.NotFound)
            }
        }

    @Test
    fun invalidRouteIdsAreNotFound() =
        runTest {
            viewModel("a b").state.test {
                assertThat(awaitItem()).isEqualTo(CardDetailUiState.NotFound)
            }
            CardDetailViewModel("../x", "a", reviews, chats, clock).state.test {
                assertThat(awaitItem()).isEqualTo(CardDetailUiState.NotFound)
            }
        }

    @Test
    fun failingRepositoryShowsTheError() =
        runTest {
            reviews.failLoading = true
            viewModel("a").state.test {
                assertThat(awaitItem()).isEqualTo(CardDetailUiState.LoadFailed)
            }
        }
}
