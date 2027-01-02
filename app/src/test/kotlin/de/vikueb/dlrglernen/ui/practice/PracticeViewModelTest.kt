package de.vikueb.dlrglernen.ui.practice

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.testing.FakeChatRepository
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeReviewRepository
import de.vikueb.dlrglernen.testing.FakeReviewRepository.Companion.DECK_ID
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.practice.PracticeUiState.Practicing
import de.vikueb.dlrglernen.ui.practice.PracticeUiState.RoundFinished
import de.vikueb.dlrglernen.ui.study.LastAnswer
import de.vikueb.dlrglernen.ui.study.StudyPhase
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class PracticeViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val decks = FakeDeckRepository(DeckSummary(DECK_ID, "San A", "", Deck.Origin.BUNDLED, 1, 3))
    private val lapsed =
        ReviewState(ReviewState.Phase.REVIEW, 1.0, 5.0, Instant.parse("2027-01-01T00:00:00Z"), Instant.EPOCH, 3, 1, 0)
    private val multipleChoice = card("mc", MultipleChoice("Welche?", listOf("x", "y"), setOf(1)))
    private val reviews =
        FakeReviewRepository(
            listOf(StudyItem(card("a"), null), StudyItem(multipleChoice, null), StudyItem(card("b"), lapsed)),
        )
    private val chats = FakeChatRepository()

    private fun viewModel(
        deckId: String = DECK_ID.value,
        multipleChoiceOnly: Boolean = false,
        cardIds: List<CardId> = emptyList(),
    ) = PracticeViewModel(deckId, multipleChoiceOnly, cardIds, decks, reviews, chats)

    private val PracticeViewModel.practicing get() = state.value as Practicing

    @Test
    fun startsWithTheLapsedCardThenTheNewOnesInDeckOrder() {
        val viewModel = viewModel()
        assertThat(viewModel.practicing.deckTitle).isEqualTo("San A")
        assertThat(viewModel.practicing.card.id.value).isEqualTo("b")
        assertThat(viewModel.practicing.position).isEqualTo(1)
        assertThat(viewModel.practicing.roundSize).isEqualTo(3)
        assertThat(viewModel.practicing.phase).isEqualTo(StudyPhase.Question)
    }

    @Test
    fun aMissedCardComesBackAndNothingIsSaved() {
        val viewModel = viewModel()
        viewModel.answer(knew = true)
        assertThat(viewModel.practicing.card.id.value).isEqualTo("b")
        viewModel.reveal()
        viewModel.answer(knew = true)
        assertThat(viewModel.practicing.card.id.value).isEqualTo("a")
        viewModel.reveal()
        assertThat(viewModel.practicing.phase).isEqualTo(StudyPhase.Answer)
        viewModel.answer(knew = false)

        viewModel.toggle(0)
        viewModel.reveal()
        assertThat(viewModel.practicing.phase).isEqualTo(StudyPhase.Checked(setOf(0)))
        viewModel.answer(knew = true) // wrong, so ignored
        viewModel.answer(knew = false)

        assertThat(viewModel.practicing.card.id.value).isEqualTo("a")
        assertThat(viewModel.practicing.retry).isTrue()
        viewModel.reveal()
        viewModel.answer(knew = true)
        assertThat(viewModel.practicing.card.id.value).isEqualTo("mc")
        assertThat(viewModel.practicing.retry).isTrue()
        viewModel.toggle(1)
        viewModel.reveal()
        viewModel.answer(knew = true)
        viewModel.lastAnswerShown()

        assertThat(viewModel.state.value).isEqualTo(RoundFinished("San A", known = 1, total = 3, hasMore = false))
        assertThat(reviews.saved).isEmpty()
    }

    @Test
    fun undoBringsTheTurnedCardBack() {
        reviews.items.value = listOf(StudyItem(card("a"), null))
        val viewModel = viewModel()
        viewModel.undo()
        viewModel.reveal()
        val before = viewModel.practicing
        viewModel.answer(knew = false)
        assertThat((viewModel.state.value as RoundFinished).lastAnswer).isEqualTo(LastAnswer(knew = false, number = 1))

        viewModel.undo()
        assertThat(viewModel.practicing).isEqualTo(before)

        viewModel.answer(knew = true)
        assertThat((viewModel.state.value as RoundFinished).known).isEqualTo(1)
        viewModel.lastAnswerShown()
        viewModel.undo()
        assertThat(viewModel.state.value).isInstanceOf(RoundFinished::class.java)
    }

    @Test
    fun aTurnedCardTurnsBackAndCannotBeAnsweredThen() {
        val viewModel = viewModel()
        viewModel.reveal()
        viewModel.hide()
        assertThat(viewModel.practicing.phase).isEqualTo(StudyPhase.Question)
        viewModel.answer(knew = true)
        assertThat(viewModel.practicing.card.id.value).isEqualTo("b")
        assertThat(viewModel.practicing.lastAnswer).isNull()
    }

    @Test
    fun answeringNeedsTheRightPhase() {
        val viewModel = viewModel(multipleChoiceOnly = true)
        viewModel.answer(knew = false)
        assertThat(viewModel.practicing.position).isEqualTo(1)
        assertThat(viewModel.practicing.card).isEqualTo(multipleChoice)
        assertThat(viewModel.practicing.roundSize).isEqualTo(1)
    }

    @Test
    fun practisesTheGivenCardsInTheirOrder() {
        val viewModel = viewModel(cardIds = listOf(CardId("mc"), CardId("weg"), CardId("a")))
        assertThat(viewModel.practicing.card).isEqualTo(multipleChoice)
        assertThat(viewModel.practicing.roundSize).isEqualTo(2)
    }

    @Test
    fun continuesWithTheNextRound() {
        reviews.items.value = (1..25).map { StudyItem(card("c$it"), null) }
        val viewModel = viewModel()
        repeat(20) {
            viewModel.reveal()
            viewModel.answer(knew = true)
        }
        viewModel.lastAnswerShown()
        assertThat(viewModel.state.value).isEqualTo(RoundFinished("San A", known = 20, total = 20, hasMore = true))

        viewModel.nextRound()
        assertThat(viewModel.practicing.card.id.value).isEqualTo("c21")
        assertThat(viewModel.practicing.roundSize).isEqualTo(5)
    }

    @Test
    fun marksCardsThatHaveAChat() {
        chats.put(DECK_ID, CardId("b"), ChatMessage(ChatMessage.Role.USER, "Frage?", Instant.EPOCH))
        assertThat(viewModel().practicing.hasChat).isTrue()
    }

    @Test
    fun anEmptyDeckIsFinishedAtOnce() {
        reviews.items.value = emptyList()
        assertThat(viewModel().state.value).isEqualTo(RoundFinished("San A", known = 0, total = 0, hasMore = false))
    }

    @Test
    fun unknownDeckIsNotFoundAndFailuresAreReported() {
        assertThat(viewModel(DeckId("weg").value).state.value).isEqualTo(PracticeUiState.NotFound)
        assertThat(viewModel("../weg").state.value).isEqualTo(PracticeUiState.NotFound)
        reviews.failLoading = true
        assertThat(viewModel().state.value).isEqualTo(PracticeUiState.LoadFailed)
    }
}
