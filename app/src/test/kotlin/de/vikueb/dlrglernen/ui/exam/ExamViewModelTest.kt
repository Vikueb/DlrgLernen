package de.vikueb.dlrglernen.ui.exam

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.exam.ExamSettings
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeExamSettingsRepository
import de.vikueb.dlrglernen.testing.FakeReviewRepository
import de.vikueb.dlrglernen.testing.FakeReviewRepository.Companion.DECK_ID
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.exam.ExamUiState.Answering
import org.junit.Rule
import org.junit.Test
import kotlin.random.Random

class ExamViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val decks = FakeDeckRepository(DeckSummary(DECK_ID, "San A", "", Deck.Origin.BUNDLED, 1, 12))
    private val questions = (1..10).map { card("mc$it", MultipleChoice("Frage $it?", listOf("a", "b", "c"), setOf(it % 3))) }
    private val several = card("several", MultipleChoice("Welche?", listOf("a", "b", "c"), setOf(0, 2)))
    private val reviews =
        FakeReviewRepository(
            listOf(StudyItem(card("qa"), null)) + (questions + several).map { StudyItem(it, null) } +
                StudyItem(card("archived", MultipleChoice("Alt?", listOf("a", "b"), setOf(0))).copy(archived = true), null),
        )
    private val saved = SavedStateHandle()
    private val examSettings = FakeExamSettingsRepository()

    private fun viewModel(
        size: Int = 5,
        deckId: String = DECK_ID.value,
        seed: Int = 3,
        passPercent: Int = 90,
    ) = ExamViewModel(deckId, size, passPercent, saved, decks, reviews, examSettings, Random(seed))

    private val ExamViewModel.answering get() = state.value as Answering

    @Test
    fun asksTheChosenNumberOfRandomActiveMultipleChoiceCards() {
        val viewModel = viewModel()
        val ids = mutableSetOf<String>()
        repeat(5) {
            assertThat(viewModel.answering.index).isEqualTo(it)
            assertThat(viewModel.answering.total).isEqualTo(5)
            ids += viewModel.answering.card.id.value
            viewModel.next()
        }
        assertThat(ids).hasSize(5)
        assertThat(ids).containsNoneOf("qa", "archived")
        assertThat(viewModel.answering.isLast).isTrue()
    }

    @Test
    fun moreQuestionsThanAvailableAsksAll() {
        assertThat(viewModel(size = 100).answering.total).isEqualTo(11)
    }

    @Test
    fun aRouteWithoutQuestionsAsksOne() {
        assertThat(viewModel(size = 0).answering.total).isEqualTo(1)
        saved.keys().forEach { saved.remove<Any>(it) }
        assertThat(viewModel(size = -3).answering.total).isEqualTo(1)
    }

    @Test
    fun selectionsStayWhenGoingBackAndForth() {
        val viewModel = viewModel()
        viewModel.toggle(1)
        viewModel.toggle(2)
        assertThat(viewModel.answering.selected).containsExactly(2)
        assertThat(viewModel.answering.unanswered).isEqualTo(4)
        viewModel.next()
        viewModel.previous()
        assertThat(viewModel.answering.selected).containsExactly(2)
        viewModel.previous()
        assertThat(viewModel.answering.index).isEqualTo(0)
    }

    @Test
    fun severalCorrectAnswersAreToggled() {
        reviews.items.value = listOf(StudyItem(several, null))
        val viewModel = viewModel()
        viewModel.toggle(0)
        viewModel.toggle(2)
        viewModel.toggle(1)
        viewModel.toggle(1)
        assertThat(viewModel.answering.selected).containsExactly(0, 2)
    }

    @Test
    fun submittingScoresExactAnswersAndCountsUnansweredAsWrong() {
        reviews.items.value = (questions.take(3) + several).map { StudyItem(it, null) }
        val viewModel = viewModel(size = 4)
        var singles = 0
        repeat(4) {
            val content = viewModel.answering.card.content as MultipleChoice
            val right = content.correctIndices.first()
            if (content.correctIndices.size > 1) {
                viewModel.toggle(right) // only half of the correct answers
            } else {
                when (singles++) {
                    0 -> viewModel.toggle((right + 1) % 3)

                    // wrong
                    1 -> viewModel.toggle(right)

                    else -> Unit // unanswered
                }
            }
            viewModel.next()
        }
        assertThat(viewModel.answering.unanswered).isEqualTo(1)
        viewModel.submit()

        val result = (viewModel.state.value as ExamUiState.Result).result
        assertThat(result.correct).isEqualTo(1)
        assertThat(result.total).isEqualTo(4)
        assertThat(result.wrong.map { it.card.id }).contains(several.id)
        assertThat(result.wrong.count { !it.answered }).isEqualTo(1)
        assertThat(reviews.saved).isEmpty()
    }

    @Test
    fun theResultIsJudgedByTheChosenPassMarkNotTheDeckFile() {
        decks.summaries.value = listOf(DeckSummary(DECK_ID, "San A", "", Deck.Origin.BUNDLED, 1, 12, passPercent = 10))
        val viewModel = viewModel(size = 2, passPercent = 70)
        viewModel.submit()

        val state = viewModel.state.value as ExamUiState.Result
        assertThat(state.passPercent).isEqualTo(70)
        assertThat(state.passed).isFalse()
    }

    @Test
    fun startingAnExamRemembersItsSettingsForTheDeck() {
        viewModel(size = 7, passPercent = 75)
        assertThat(examSettings.stored).containsExactly(DECK_ID, ExamSettings(7, 75))
    }

    @Test
    fun aRestoredExamDoesNotSaveItsSettingsAgain() {
        viewModel(size = 7, passPercent = 75)
        examSettings.stored.clear()

        viewModel(size = 7, passPercent = 75)

        assertThat(examSettings.stored).isEmpty()
    }

    @Test
    fun aDeckWithoutQuestionsRemembersNothing() {
        viewModel(deckId = "fehlt")
        assertThat(examSettings.stored).isEmpty()
    }

    @Test
    fun theExamSurvivesTheProcess() {
        val first = viewModel()
        first.toggle(1)
        first.next()
        first.toggle(0)
        val asked = first.answering.card

        val restored = viewModel(seed = 99)
        assertThat(restored.answering.card).isEqualTo(asked)
        assertThat(restored.answering.selected).containsExactly(0)
        restored.previous()
        assertThat(restored.answering.selected).containsExactly(1)

        restored.submit()
        assertThat(viewModel(seed = 7).state.value).isInstanceOf(ExamUiState.Result::class.java)
    }

    @Test
    fun aDeletedCardDropsOutAfterARestart() {
        val first = viewModel(size = 2)
        val asked = first.answering.card.id
        reviews.items.value = reviews.items.value.filterNot { it.card.id == asked }
        assertThat(viewModel().answering.total).isEqualTo(1)
    }

    @Test
    fun aRestoredExamKeepsItsCurrentCardWhenAnEarlierOneWasDeleted() {
        val first = viewModel(size = 3)
        val firstCard = first.answering.card.id
        first.next()
        first.next()
        val current = first.answering.card
        reviews.items.value = reviews.items.value.filterNot { it.card.id == firstCard }

        val restored = viewModel()
        assertThat(restored.answering.card).isEqualTo(current)
        assertThat(restored.answering.index).isEqualTo(1)
        assertThat(restored.answering.total).isEqualTo(2)
    }

    @Test
    fun restoredAnswersKeepOnlyOptionsThatStillExist() {
        saved["exam.cards"] = arrayListOf("mc1", "mc2")
        saved["exam.answers"] = arrayListOf("0,7,x", "")
        val restored = viewModel()
        assertThat(restored.answering.card.id.value).isEqualTo("mc1")
        assertThat(restored.answering.selected).containsExactly(0)
        assertThat(restored.answering.unanswered).isEqualTo(1)
    }

    @Test
    fun aSubmittedExamWhoseCardsWereAllDeletedSaysSo() {
        viewModel(size = 2).submit()
        reviews.items.value = listOf(StudyItem(card("qa"), null))
        assertThat(viewModel().state.value).isEqualTo(ExamUiState.Gone)
    }

    @Test
    fun aDeckWithoutMultipleChoiceHasNoQuestions() {
        reviews.items.value = listOf(StudyItem(card("qa"), null))
        assertThat(viewModel().state.value).isEqualTo(ExamUiState.NoQuestions)
    }

    @Test
    fun unknownDeckIsNotFoundAndFailuresAreReported() {
        assertThat(viewModel(deckId = "weg").state.value).isEqualTo(ExamUiState.NotFound)
        assertThat(viewModel(deckId = "../weg").state.value).isEqualTo(ExamUiState.NotFound)
        reviews.failLoading = true
        assertThat(viewModel().state.value).isEqualTo(ExamUiState.LoadFailed)
    }
}
