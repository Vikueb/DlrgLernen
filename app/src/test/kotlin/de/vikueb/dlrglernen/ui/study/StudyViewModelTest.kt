package de.vikueb.dlrglernen.ui.study

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.fsrs.FsrsScheduler
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeReviewRepository
import de.vikueb.dlrglernen.testing.FakeReviewRepository.Companion.DECK_ID
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.MutableClock
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.format.NextDue
import de.vikueb.dlrglernen.ui.study.StudyUiState.Studying
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class StudyViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-20T09:00:00Z"))
    private val decks = FakeDeckRepository(DeckSummary(DECK_ID, "San A", "", Deck.Origin.BUNDLED, 1, 2))
    private val reviews = FakeReviewRepository(listOf(StudyItem(card("a"), null), StudyItem(card("b"), null)))

    private fun viewModel(deckId: DeckId = DECK_ID) = StudyViewModel(deckId.value, decks, reviews, FsrsScheduler(), clock)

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
        assertThat(viewModel.studying.failedRating).isEqualTo(Rating.GOOD)
        viewModel.saveErrorShown()
        assertThat(viewModel.studying.failedRating).isNull()

        reviews.failSaving = false
        viewModel.rate(Rating.GOOD)
        assertThat(viewModel.studying.card.id.value).isEqualTo("b")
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
    fun unknownDeckIsNotFoundAndFailuresAreReported() {
        assertThat(viewModel(DeckId("weg")).state.value).isEqualTo(StudyUiState.NotFound)
        decks.failing = true
        assertThat(viewModel().state.value).isEqualTo(StudyUiState.LoadFailed)
    }
}
