package de.vikueb.dlrglernen.ui.study

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.fsrs.FsrsScheduler
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.session.DailyCounts
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.testing.FakeChatRepository
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeReviewRepository
import de.vikueb.dlrglernen.testing.FakeReviewRepository.Companion.DECK_ID
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.MutableClock
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.format.NextDue
import de.vikueb.dlrglernen.ui.study.StudyUiState.Studying
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.Instant

class StudyViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-20T09:00:00Z"))
    private val decks = FakeDeckRepository(DeckSummary(DECK_ID, "San A", "", Deck.Origin.BUNDLED, 1, 2))
    private val reviews = FakeReviewRepository(listOf(StudyItem(card("a"), null), StudyItem(card("b"), null)))

    private fun viewModel(deckId: DeckId = DECK_ID) = viewModel(deckId.value)

    private val chats = FakeChatRepository()

    private fun viewModel(
        rawDeckId: String,
        multipleChoiceOnly: Boolean = false,
    ) = StudyViewModel(rawDeckId, multipleChoiceOnly, decks, reviews, chats, FsrsScheduler(), clock)

    private val StudyViewModel.studying get() = state.value as Studying

    @Test
    fun showsTheFirstCardWithProgressAndIntervalPreviews() {
        val studying = viewModel().studying

        assertThat(studying.deckTitle).isEqualTo("San A")
        assertThat(studying.card.id.value).isEqualTo("a")
        assertThat(studying.phase).isEqualTo(StudyPhase.Question)
        assertThat(studying.reviewed).isEqualTo(0)
        assertThat(studying.remaining).isEqualTo(2)
        assertThat(studying.intervals[Rating.AGAIN]).isEqualTo(Interval.Minutes(1))
        assertThat(studying.intervals[Rating.EASY]).isInstanceOf(Interval.Days::class.java)
    }

    @Test
    fun marksCardsThatHaveAChat() {
        val viewModel = viewModel()
        assertThat(viewModel.studying.hasChat).isFalse()

        chats.put(DECK_ID, CardId("a"), ChatMessage(ChatMessage.Role.USER, "Frage?", Instant.EPOCH))
        assertThat(viewModel.studying.hasChat).isTrue()

        viewModel.reveal()
        viewModel.rate(Rating.EASY)
        assertThat(viewModel.studying.card.id.value).isEqualTo("b")
        assertThat(viewModel.studying.hasChat).isFalse()
    }

    @Test
    fun ratingIsIgnoredBeforeTheAnswerIsShown() {
        val viewModel = viewModel()
        viewModel.rate(Rating.GOOD)
        assertThat(reviews.saved).isEmpty()
    }

    @Test
    fun ratingSavesAndMovesOnFailedCardsComeBackAfterTheOthers() {
        val viewModel = viewModel()
        viewModel.reveal()
        assertThat(viewModel.studying.phase).isEqualTo(StudyPhase.Answer)

        viewModel.rate(Rating.AGAIN)

        assertThat(reviews.saved).hasSize(1)
        assertThat(viewModel.studying.card.id.value).isEqualTo("b")
        assertThat(viewModel.studying.reviewed).isEqualTo(1)
        assertThat(viewModel.studying.remaining).isEqualTo(2)

        viewModel.reveal()
        viewModel.rate(Rating.EASY)
        assertThat(viewModel.studying.card.id.value).isEqualTo("a")
    }

    @Test
    fun finishesWithTheNextDueTime() {
        reviews.items.value = reviews.items.value.take(1)
        val viewModel = viewModel()
        viewModel.reveal()
        viewModel.rate(Rating.EASY)

        val finished = viewModel.state.value as StudyUiState.Finished
        assertThat(finished.reviewed).isEqualTo(1)
        assertThat(finished.nextDue).isInstanceOf(NextDue.InDays::class.java)
    }

    @Test
    fun emptyPlanFinishesRightAway() {
        reviews.items.value = emptyList()
        assertThat(viewModel().state.value).isEqualTo(StudyUiState.Finished("San A", 0, NextDue.None))
    }

    @Test
    fun failedSaveKeepsTheCardAndOffersARetry() {
        val viewModel = viewModel()
        viewModel.reveal()
        reviews.failSaving = true

        viewModel.rate(Rating.GOOD)

        assertThat(viewModel.studying.card.id.value).isEqualTo("a")
        assertThat(viewModel.studying.saving).isFalse()
        assertThat(viewModel.studying.failedSave).isEqualTo(FailedSave(Rating.GOOD, attempt = 1))
        viewModel.saveErrorShown()
        assertThat(viewModel.studying.failedSave).isNull()

        // The same rating failing again is a new event, so the message is shown again.
        viewModel.rate(Rating.GOOD)
        assertThat(viewModel.studying.failedSave).isEqualTo(FailedSave(Rating.GOOD, attempt = 2))

        reviews.failSaving = false
        viewModel.rate(Rating.GOOD)
        assertThat(viewModel.studying.card.id.value).isEqualTo("b")
    }

    @Test
    fun whileSavingRatingsAreIgnored() {
        val gate = CompletableDeferred<Unit>()
        reviews.saveGate = gate
        val viewModel = viewModel()
        viewModel.reveal()

        viewModel.rate(Rating.GOOD)
        assertThat(viewModel.studying.saving).isTrue()
        viewModel.rate(Rating.EASY)

        gate.complete(Unit)
        assertThat(reviews.saved).hasSize(1)
        assertThat(viewModel.studying.card.id.value).isEqualTo("b")
        assertThat(viewModel.studying.saving).isFalse()
    }

    @Test
    fun aFailedCardComesBeforeNewCardsOnceItIsDue() {
        reviews.items.value = listOf("a", "b", "c").map { StudyItem(card(it), null) }
        val viewModel = viewModel()
        viewModel.reveal()
        viewModel.rate(Rating.AGAIN)
        assertThat(viewModel.studying.card.id.value).isEqualTo("b")

        clock.now += Duration.ofMinutes(2)
        viewModel.reveal()
        viewModel.rate(Rating.GOOD)
        assertThat(viewModel.studying.card.id.value).isEqualTo("a")
    }

    @Test
    fun afterMidnightTheDailyCountsStartAgain() {
        clock.now = Instant.parse("2026-12-20T22:50:00Z") // 23:50 in Berlin
        val viewModel = viewModel()
        assertThat(reviews.studiedSinceCalls.last()).isEqualTo(Instant.parse("2026-12-19T23:00:00Z"))

        clock.now = Instant.parse("2026-12-20T23:10:00Z")
        viewModel.reveal()
        viewModel.rate(Rating.GOOD)
        assertThat(reviews.studiedSinceCalls.last()).isEqualTo(Instant.parse("2026-12-20T23:00:00Z"))
    }

    @Test
    fun finishedCountsDistinctCardsNotRatings() {
        reviews.items.value = reviews.items.value.take(1)
        val viewModel = viewModel()
        listOf(Rating.AGAIN, Rating.GOOD, Rating.GOOD).forEach {
            viewModel.reveal()
            viewModel.rate(it)
        }

        assertThat(reviews.saved).hasSize(3)
        assertThat((viewModel.state.value as StudyUiState.Finished).reviewed).isEqualTo(1)
    }

    @Test
    fun multipleChoiceSelectsAndChecks() {
        reviews.items.value =
            listOf(StudyItem(card("mc", MultipleChoice("Welche?", listOf("x", "y", "z"), setOf(0, 2))), null))
        val viewModel = viewModel()

        viewModel.reveal()
        assertThat(viewModel.studying.phase).isEqualTo(StudyPhase.Choosing())
        viewModel.toggle(0)
        viewModel.toggle(1)
        viewModel.reveal()
        assertThat(viewModel.studying.phase).isEqualTo(StudyPhase.Checked(setOf(0, 1)))
    }

    @Test
    fun theMultipleChoiceFilterPlansOnlyMultipleChoiceCards() {
        val multipleChoice = card("mc", MultipleChoice("Welche?", listOf("x", "y"), setOf(1)))
        reviews.items.value = listOf(StudyItem(card("a"), null), StudyItem(multipleChoice, null))
        val viewModel = viewModel(DECK_ID.value, multipleChoiceOnly = true)

        assertThat(viewModel.studying.card).isEqualTo(multipleChoice)
        assertThat(viewModel.studying.remaining).isEqualTo(1)
        viewModel.toggle(1)
        viewModel.reveal()
        viewModel.rate(Rating.EASY)

        assertThat(reviews.saved).hasSize(1)
        assertThat(viewModel.state.value).isInstanceOf(StudyUiState.Finished::class.java)
    }

    @Test
    fun theFilterKeepsTheDailyLimitsAndTellsWhenOtherCardsAreStillDue() {
        val mc = (1..2).map { card("mc$it", MultipleChoice("Welche $it?", listOf("x", "y"), setOf(0))) }
        val dueReview = ReviewState(ReviewState.Phase.REVIEW, 3.0, 5.0, clock.now - Duration.ofHours(1), Instant.EPOCH, 2, 0, 0)
        reviews.items.value = listOf(StudyItem(card("qa"), dueReview)) + mc.map { StudyItem(it, null) }
        reviews.studied = DailyCounts(newCards = 19)
        val viewModel = viewModel(DECK_ID.value, multipleChoiceOnly = true)

        assertThat(viewModel.studying.multipleChoiceOnly).isTrue()
        assertThat(viewModel.studying.remaining).isEqualTo(1)
        reviews.studied = DailyCounts(newCards = 20)
        viewModel.toggle(0)
        viewModel.reveal()
        viewModel.rate(Rating.EASY)

        val finished = viewModel.state.value as StudyUiState.Finished
        assertThat(finished.multipleChoiceOnly).isTrue()
        assertThat(finished.othersDue).isTrue()
    }

    @Test
    fun withoutOtherDueCardsTheFilteredFinishSaysNothingMore() {
        reviews.items.value = listOf(StudyItem(card("mc", MultipleChoice("Welche?", listOf("x", "y"), setOf(0))), null))
        val viewModel = viewModel(DECK_ID.value, multipleChoiceOnly = true)
        viewModel.toggle(0)
        viewModel.reveal()
        viewModel.rate(Rating.EASY)
        assertThat((viewModel.state.value as StudyUiState.Finished).othersDue).isFalse()
    }

    @Test
    fun unknownDeckIsNotFoundAndFailuresAreReported() {
        assertThat(viewModel(DeckId("weg")).state.value).isEqualTo(StudyUiState.NotFound)
        assertThat(viewModel("../weg").state.value).isEqualTo(StudyUiState.NotFound)
        decks.failing = true
        assertThat(viewModel().state.value).isEqualTo(StudyUiState.LoadFailed)
    }
}
