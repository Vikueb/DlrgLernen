package de.vikueb.dlrglernen.ui.exam

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.exam.ExamAnswer
import de.vikueb.dlrglernen.domain.exam.sampleExam
import de.vikueb.dlrglernen.domain.exam.scoreExam
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.session.multipleChoiceOnly
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.ui.exam.ExamUiState.Answering
import de.vikueb.dlrglernen.ui.study.StudyPhase
import de.vikueb.dlrglernen.ui.study.hasSeveralAnswers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.random.Random

/** What the exam screen can ask its view model to do. */
interface ExamActions {
    fun toggle(option: Int)

    fun previous()

    fun next()

    /** Ends the exam and shows the result (the screen asks first). */
    fun submit()
}

/**
 * The exam simulation: [questions] random active multiple-choice cards of the deck, answered without feedback and
 * scored on [submit]. Nothing is saved to the schedule. The drawn cards, the answers, the position and whether it
 * was submitted live in [savedState], so the exam survives rotation and process death.
 */
@HiltViewModel(assistedFactory = ExamViewModel.Factory::class)
class ExamViewModel
    @AssistedInject
    constructor(
        @Assisted deckId: String,
        @Assisted private val questions: Int,
        private val savedState: SavedStateHandle,
        private val decks: DeckRepository,
        private val reviews: ReviewRepository,
        private val random: Random,
    ) : ViewModel(),
        ExamActions {
        @AssistedFactory
        interface Factory {
            fun create(
                deckId: String,
                questions: Int,
            ): ExamViewModel
        }

        private val requestedDeck = DeckId.parseOrNull(deckId)

        private val mutableState = MutableStateFlow<ExamUiState>(ExamUiState.Loading)
        val state: StateFlow<ExamUiState> = mutableState.asStateFlow()

        private var deckTitle = ""
        private var cards: List<Card> = emptyList()
        private var answers: List<Set<Int>> = emptyList()
        private var position = 0

        init {
            viewModelScope.launch { load() }
        }

        override fun toggle(option: Int) {
            val answering = mutableState.value as? Answering ?: return
            val toggled = StudyPhase.Choosing(answering.selected).toggle(option, answering.content.hasSeveralAnswers)
            answers = answers.toMutableList().also { it[position] = (toggled as StudyPhase.Choosing).selected }
            save()
            show()
        }

        override fun previous() = moveTo(position - 1)

        override fun next() = moveTo(position + 1)

        override fun submit() {
            if (mutableState.value !is Answering) return
            savedState[SUBMITTED] = true
            show()
        }

        private fun moveTo(index: Int) {
            if (mutableState.value !is Answering || index !in cards.indices) return
            position = index
            save()
            show()
        }

        private suspend fun load() {
            suspendRunCatching {
                val summary = decks.observeSummaries().first().find { it.id == requestedDeck }
                if (summary == null) {
                    mutableState.value = ExamUiState.NotFound
                    return@suspendRunCatching
                }
                deckTitle = summary.title
                val available =
                    reviews
                        .studyItems(summary.id)
                        .filterNot { it.card.archived }
                        .multipleChoiceOnly()
                        .map { it.card }
                restoreOrDraw(available)
                show()
            }.onFailure {
                Timber.e(it, "Cannot load the exam")
                mutableState.value = ExamUiState.LoadFailed
            }
        }

        /** The saved exam (without cards deleted meanwhile), or a new draw that is saved right away. */
        private fun restoreOrDraw(available: List<Card>) {
            val savedIds = savedState.get<ArrayList<String>>(CARDS)
            if (savedIds == null) {
                cards = sampleExam(available, questions, random)
                answers = cards.map { emptySet() }
                position = 0
            } else {
                val byId = available.associateBy { it.id }
                val savedAnswers = savedState.get<ArrayList<String>>(ANSWERS).orEmpty()
                val restored =
                    savedIds.mapIndexedNotNull { index, id ->
                        CardId.parseOrNull(id)?.let(byId::get)?.let { it to decode(savedAnswers.getOrNull(index), it) }
                    }
                cards = restored.map { it.first }
                answers = restored.map { it.second }
                position = savedState.get<Int>(POSITION)?.coerceIn(0, (cards.size - 1).coerceAtLeast(0)) ?: 0
            }
            save()
        }

        private fun save() {
            savedState[CARDS] = ArrayList(cards.map { it.id.value })
            savedState[ANSWERS] = ArrayList(answers.map { it.sorted().joinToString(",") })
            savedState[POSITION] = position
        }

        private fun show() {
            mutableState.value =
                when {
                    cards.isEmpty() -> {
                        ExamUiState.NoQuestions
                    }

                    savedState.get<Boolean>(SUBMITTED) == true -> {
                        ExamUiState.Result(deckTitle, scoreExam(cards.zip(answers) { card, selected -> ExamAnswer(card, selected) }))
                    }

                    else -> {
                        Answering(deckTitle, cards[position], position, cards.size, answers[position], answers.count { it.isEmpty() })
                    }
                }
        }

        /** The saved selection, limited to the card's options (it may have changed with a deck update). */
        private fun decode(
            answer: String?,
            card: Card,
        ): Set<Int> {
            val options = (card.content as MultipleChoice).options.indices
            return answer
                ?.split(',')
                ?.mapNotNull { it.toIntOrNull() }
                ?.filter { it in options }
                ?.toSet()
                .orEmpty()
        }

        private companion object {
            const val CARDS = "exam.cards"
            const val ANSWERS = "exam.answers"
            const val POSITION = "exam.position"
            const val SUBMITTED = "exam.submitted"
        }
    }
