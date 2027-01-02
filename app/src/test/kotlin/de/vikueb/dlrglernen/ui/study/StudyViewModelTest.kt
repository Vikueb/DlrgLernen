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

    /** Known long enough that one more good answer finishes it for today. */
    private val mature = ReviewState(ReviewState.Phase.REVIEW, 3.0, 5.0, clock.now - Duration.ofHours(1), Instant.EPOCH, 2, 0, 0)

    private val StudyViewModel.studying get() = state.value as Studying

    @Test
    fun showsTheFirstCardWithProgressAndIntervalPreviews() {
        val studying = viewModel().studying

        assertThat(studying.deckTitle).isEqualTo("San A")
        assertThat(studying.card.id.value).isEqualTo("a")
        assertThat(studying.phase).isEqualTo(StudyPhase.Question)
        assertThat(studying.reviewed).isEqualTo(0)
        assertThat(studying.remaining).isEqualTo(2)
        assertThat(studying.intervals).isNull()
    }

    @Test
    fun revealingShowsWhatEachAnswerWouldSchedule() {
        val viewModel = viewModel()
        viewModel.reveal()
        assertThat(viewModel.studying.intervals).isEqualTo(AnswerIntervals(Interval.Minutes(1), Interval.Minutes(10)))
    }

    @Test
    fun aKnownCardIsGoodOrHardAfterLongThinkingAndAMissedOneAgain() {
        reviews.items.value = listOf("a", "b", "c").map { StudyItem(card(it), null) }
        val viewModel = viewModel()
        viewModel.questionVisible()

        clock.now += Duration.ofSeconds(39)
        viewModel.reveal()
        clock.now += Duration.ofMinutes(3) // reading the answer does not count
        viewModel.answer(knew = true)

        clock.now += Duration.ofSeconds(40)
        viewModel.reveal()
        viewModel.answer(knew = true)

        clock.now += Duration.ofSeconds(1)
        viewModel.reveal()
        viewModel.answer(knew = false)

        assertThat(reviews.saved.map { it.log.rating }).containsExactly(Rating.GOOD, Rating.HARD, Rating.AGAIN).inOrder()
    }

    @Test
    fun timeInTheBackgroundDoesNotCountAsThinking() {
        val viewModel = viewModel()
        viewModel.questionVisible()
        clock.now += Duration.ofSeconds(5)
        viewModel.questionHidden()
        clock.now += Duration.ofMinutes(10)
        viewModel.questionVisible()
        viewModel.reveal()
        viewModel.answer(knew = true)
        assertThat(
            reviews.saved
                .single()
                .log.rating,
        ).isEqualTo(Rating.GOOD)
    }

    @Test
    fun turningTheCardBackHidesTheAnswerAndKeepsTheFirstThinkingTime() {
        val viewModel = viewModel()
        viewModel.questionVisible()
        clock.now += Duration.ofSeconds(10)
        viewModel.reveal()
        val intervals = viewModel.studying.intervals

        viewModel.hide()
        assertThat(viewModel.studying.phase).isEqualTo(StudyPhase.Question)
        viewModel.answer(knew = true)
        assertThat(reviews.saved).isEmpty()

        clock.now += Duration.ofMinutes(1) // looking at the question again does not count
        viewModel.reveal()
        assertThat(viewModel.studying.thinkingTime).isEqualTo(Duration.ofSeconds(10))
        assertThat(viewModel.studying.intervals).isEqualTo(intervals)
        viewModel.answer(knew = true)
        assertThat(
            reviews.saved
                .single()
                .log.rating,
        ).isEqualTo(Rating.GOOD)
    }

    @Test
    fun aCheckedMultipleChoiceCardCannotBeTurnedBack() {
        reviews.items.value = listOf(StudyItem(card("mc", MultipleChoice("Welche?", listOf("x", "y"), setOf(1))), null))
        val viewModel = viewModel()
        viewModel.toggle(1)
        viewModel.reveal()
        viewModel.hide()
        assertThat(viewModel.studying.phase).isEqualTo(StudyPhase.Checked(setOf(1)))
    }

    @Test
    fun whileSavingTheCardIsNotTurnedBack() {
        val pending = CompletableDeferred<Unit>()
        reviews.saveGate = pending
        val viewModel = viewModel()
        viewModel.reveal()
        viewModel.answer(knew = true)
        viewModel.hide()
        assertThat(viewModel.studying.phase).isEqualTo(StudyPhase.Answer)
        pending.complete(Unit)
    }

    @Test
    fun undoBringsTheCardBackRevealedAsIfItHadNotBeenRated() {
        val viewModel = viewModel()
        viewModel.reveal()
        val before = viewModel.studying
        viewModel.answer(knew = false)
        assertThat(viewModel.studying.card.id.value).isEqualTo("b")
        assertThat(viewModel.studying.lastAnswer).isEqualTo(LastAnswer(knew = false, number = 1))

        viewModel.undo()

        assertThat(viewModel.studying).isEqualTo(before)
        assertThat(reviews.saved).isEmpty()
        assertThat(
            reviews.items.value
                .first()
                .review,
        ).isNull()

        viewModel.answer(knew = true)
        assertThat(
            reviews.saved
                .single()
                .log.rating,
        ).isEqualTo(Rating.GOOD)
        assertThat(viewModel.studying.lastAnswer).isEqualTo(LastAnswer(knew = true, number = 2))
    }

    @Test
    fun theLastCardCanBeUndoneFromTheFinishedScreen() {
        reviews.items.value = listOf(StudyItem(card("a"), mature))
        val viewModel = viewModel()
        viewModel.reveal()
        viewModel.answer(knew = true)
        assertThat((viewModel.state.value as StudyUiState.Finished).lastAnswer).isEqualTo(LastAnswer(knew = true, number = 1))

        viewModel.undo()
        assertThat(viewModel.studying.card.id.value).isEqualTo("a")
        viewModel.answer(knew = true)
        assertThat((viewModel.state.value as StudyUiState.Finished).reviewed).isEqualTo(1)
    }

    @Test
    fun undoEndsWithItsMessageAndHappensOnlyOnce() {
        val viewModel = viewModel()
        viewModel.undo()
        viewModel.reveal()
        viewModel.answer(knew = true)
        viewModel.lastAnswerShown()
        assertThat(viewModel.studying.lastAnswer).isNull()
        viewModel.undo()
        assertThat(reviews.saved).hasSize(1)
    }

    @Test
    fun aFailedUndoIsOfferedAgain() {
        val viewModel = viewModel()
        viewModel.reveal()
        viewModel.answer(knew = true)
        reviews.failSaving = true
        viewModel.undo()

        assertThat(viewModel.studying.card.id.value).isEqualTo("b")
        assertThat(viewModel.studying.saving).isFalse()
        assertThat(viewModel.studying.lastAnswer).isEqualTo(LastAnswer(knew = true, number = 2, undoFailed = true))

        reviews.failSaving = false
        viewModel.undo()
        assertThat(viewModel.studying.card.id.value).isEqualTo("a")
        assertThat(reviews.saved).isEmpty()
    }

    @Test
    fun aWronglyCheckedMultipleChoiceCardCannotBeKnown() {
        reviews.items.value = listOf(StudyItem(card("mc", MultipleChoice("Welche?", listOf("x", "y"), setOf(1))), null))
        val viewModel = viewModel()
        viewModel.toggle(0)
        viewModel.reveal()
        viewModel.answer(knew = true)
        assertThat(reviews.saved).isEmpty()
        viewModel.answer(knew = false)
        assertThat(reviews.saved).hasSize(1)
    }

    @Test
    fun marksCardsThatHaveAChat() {
        val viewModel = viewModel()
        assertThat(viewModel.studying.hasChat).isFalse()

        chats.put(DECK_ID, CardId("a"), ChatMessage(ChatMessage.Role.USER, "Frage?", Instant.EPOCH))
        assertThat(viewModel.studying.hasChat).isTrue()

        viewModel.reveal()
        viewModel.answer(knew = true)
        assertThat(viewModel.studying.card.id.value).isEqualTo("b")
        assertThat(viewModel.studying.hasChat).isFalse()
    }

    @Test
    fun ratingIsIgnoredBeforeTheAnswerIsShown() {
        val viewModel = viewModel()
        viewModel.answer(knew = true)
        assertThat(reviews.saved).isEmpty()
    }

    @Test
    fun ratingSavesAndMovesOnFailedCardsComeBackAfterTheOthers() {
        val viewModel = viewModel()
        viewModel.reveal()
        assertThat(viewModel.studying.phase).isEqualTo(StudyPhase.Answer)

        viewModel.answer(knew = false)

        assertThat(reviews.saved).hasSize(1)
        assertThat(viewModel.studying.card.id.value).isEqualTo("b")
        assertThat(viewModel.studying.reviewed).isEqualTo(1)
        assertThat(viewModel.studying.remaining).isEqualTo(2)

        viewModel.reveal()
        viewModel.answer(knew = true)
        assertThat(viewModel.studying.card.id.value).isEqualTo("a")
    }

    @Test
    fun finishesWithTheNextDueTime() {
        reviews.items.value = listOf(StudyItem(card("a"), mature))
        val viewModel = viewModel()
        viewModel.reveal()
        viewModel.answer(knew = true)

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

        viewModel.answer(knew = true)

        assertThat(viewModel.studying.card.id.value).isEqualTo("a")
        assertThat(viewModel.studying.saving).isFalse()
        assertThat(viewModel.studying.failedSave).isEqualTo(FailedSave(knew = true, attempt = 1))
        viewModel.saveErrorShown()
        assertThat(viewModel.studying.failedSave).isNull()

        // The same rating failing again is a new event, so the message is shown again.
        viewModel.answer(knew = true)
        assertThat(viewModel.studying.failedSave).isEqualTo(FailedSave(knew = true, attempt = 2))

        reviews.failSaving = false
        viewModel.answer(knew = true)
        assertThat(viewModel.studying.card.id.value).isEqualTo("b")
    }

    @Test
    fun whileSavingRatingsAreIgnored() {
        val gate = CompletableDeferred<Unit>()
        reviews.saveGate = gate
        val viewModel = viewModel()
        viewModel.reveal()

        viewModel.answer(knew = true)
        assertThat(viewModel.studying.saving).isTrue()
        viewModel.answer(knew = true)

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
        viewModel.answer(knew = false)
        assertThat(viewModel.studying.card.id.value).isEqualTo("b")

        clock.now += Duration.ofMinutes(2)
        viewModel.reveal()
        viewModel.answer(knew = true)
        assertThat(viewModel.studying.card.id.value).isEqualTo("a")
    }

    @Test
    fun afterMidnightTheDailyCountsStartAgain() {
        clock.now = Instant.parse("2026-12-20T22:50:00Z") // 23:50 in Berlin
        val viewModel = viewModel()
        assertThat(reviews.studiedSinceCalls.last()).isEqualTo(Instant.parse("2026-12-19T23:00:00Z"))

        clock.now = Instant.parse("2026-12-20T23:10:00Z")
        viewModel.reveal()
        viewModel.answer(knew = true)
        assertThat(reviews.studiedSinceCalls.last()).isEqualTo(Instant.parse("2026-12-20T23:00:00Z"))
    }

    @Test
    fun finishedCountsDistinctCardsNotRatings() {
        reviews.items.value = reviews.items.value.take(1)
        val viewModel = viewModel()
        listOf(false, true, true).forEach {
            viewModel.reveal()
            viewModel.answer(it)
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
        reviews.items.value = listOf(StudyItem(card("a"), null), StudyItem(multipleChoice, mature))
        val viewModel = viewModel(DECK_ID.value, multipleChoiceOnly = true)

        assertThat(viewModel.studying.card).isEqualTo(multipleChoice)
        assertThat(viewModel.studying.remaining).isEqualTo(1)
        viewModel.toggle(1)
        viewModel.reveal()
        viewModel.answer(knew = true)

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
        repeat(2) {
            // a new card comes back once in its first session
            viewModel.toggle(0)
            viewModel.reveal()
            viewModel.answer(knew = true)
        }

        val finished = viewModel.state.value as StudyUiState.Finished
        assertThat(finished.multipleChoiceOnly).isTrue()
        assertThat(finished.othersDue).isTrue()
    }

    @Test
    fun withoutOtherDueCardsTheFilteredFinishSaysNothingMore() {
        reviews.items.value = listOf(StudyItem(card("mc", MultipleChoice("Welche?", listOf("x", "y"), setOf(0))), mature))
        val viewModel = viewModel(DECK_ID.value, multipleChoiceOnly = true)
        viewModel.toggle(0)
        viewModel.reveal()
        viewModel.answer(knew = true)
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
