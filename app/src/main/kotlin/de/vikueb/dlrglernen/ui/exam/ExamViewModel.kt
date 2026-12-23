package de.vikueb.dlrglernen.ui.exam

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.di.ExamRandom
import de.vikueb.dlrglernen.domain.exam.ExamAnswer
import de.vikueb.dlrglernen.domain.exam.ExamSettings
import de.vikueb.dlrglernen.domain.exam.ExamSettingsRepository
import de.vikueb.dlrglernen.domain.exam.sampleExam
import de.vikueb.dlrglernen.domain.exam.scoreExam
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.repository.summary
import de.vikueb.dlrglernen.domain.session.multipleChoiceOnly
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.ui.exam.ExamUiState.Answering
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.random.Random

// Both assisted arguments are Ints, so Dagger tells them apart by these names.
private const val QUESTIONS_ARG = "questions"
private const val PASS_PERCENT_ARG = "passPercent"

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
 * scored on [submit] against [passPercent]. Starting a new exam remembers both for the deck's next exam; nothing is
 * saved to the schedule. The drawn cards, the answers, the position and whether it was submitted live in
 * [savedState], so the exam survives rotation and process death.
 */
@HiltViewModel(assistedFactory = ExamViewModel.Factory::class)
class ExamViewModel
    @AssistedInject
    constructor(
        @Assisted deckId: String,
        @Assisted(QUESTIONS_ARG) private val questions: Int,
        @Assisted(PASS_PERCENT_ARG) private val passPercent: Int,
        private val savedState: SavedStateHandle,
        private val decks: DeckRepository,
        private val reviews: ReviewRepository,
        private val examSettings: ExamSettingsRepository,
        @param:ExamRandom private val random: Random,
    ) : ViewModel(),
        ExamActions {
        @AssistedFactory
        interface Factory {
            fun create(
                deckId: String,
                @Assisted(QUESTIONS_ARG) questions: Int,
                @Assisted(PASS_PERCENT_ARG) passPercent: Int,
            ): ExamViewModel
        }

        private val requestedDeck = DeckId.parseOrNull(deckId)

        private val mutableState = MutableStateFlow<ExamUiState>(ExamUiState.Loading)
        val state: StateFlow<ExamUiState> = mutableState.asStateFlow()

        private var deckTitle = ""
        private var answers: List<ExamAnswer> = emptyList()
        private var position = 0

        init {
            viewModelScope.launch { load() }
        }

        override fun toggle(option: Int) {
            val answering = mutableState.value as? Answering ?: return
            val question = answering.question
            answers =
                answers.toMutableList().also { it[position] = question.copy(selected = question.content.toggle(question.selected, option)) }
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
            if (mutableState.value !is Answering || index !in answers.indices) return
            position = index
            save()
            show()
        }

        private suspend fun load() {
            suspendRunCatching {
                val summary = decks.summary(requestedDeck)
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
                val restored = savedState.get<ArrayList<String>>(CARDS) != null
                if (restored) {
                    restore(available)
                } else {
                    draw(available)
                    if (answers.isNotEmpty()) remember(summary.id)
                }
                mutableState.value =
                    when {
                        answers.isNotEmpty() -> state()
                        restored -> ExamUiState.Gone
                        else -> ExamUiState.NoQuestions
                    }
            }.onFailure {
                Timber.e(it, "Cannot load the exam")
                mutableState.value = ExamUiState.LoadFailed
            }
        }

        /** Prefills the next exam of [deck]; only for a newly drawn exam, and an exam without it still runs. */
        private suspend fun remember(deck: DeckId) {
            suspendRunCatching { examSettings.save(deck, ExamSettings(questions.coerceAtLeast(1), passPercent)) }
                .onFailure { Timber.w(it, "Cannot remember the exam settings") }
        }

        private fun draw(available: List<Card>) {
            if (available.isEmpty()) return
            answers = sampleExam(available, questions.coerceAtLeast(1), random).map { ExamAnswer(it, emptySet()) }
            position = 0
            save()
        }

        /**
         * The saved exam without cards deleted meanwhile, each selection limited to options that still exist; it
         * stays on the saved current card, or near its old position if that card is gone.
         */
        private fun restore(available: List<Card>) {
            val byId = available.associateBy { it.id }
            val savedIds = savedState.get<ArrayList<String>>(CARDS).orEmpty()
            val savedAnswers = savedState.get<ArrayList<String>>(ANSWERS).orEmpty()
            answers =
                savedIds.mapIndexedNotNull { index, id ->
                    CardId.parseOrNull(id)?.let(byId::get)?.let { ExamAnswer(it, decode(savedAnswers.getOrNull(index), it)) }
                }
            val current = savedState.get<String>(CURRENT)
            val savedPosition = savedState.get<Int>(POSITION) ?: 0
            position =
                answers.indexOfFirst { it.card.id.value == current }.takeIf { it >= 0 }
                    ?: savedPosition.coerceIn(0, (answers.size - 1).coerceAtLeast(0))
            save()
        }

        private fun save() {
            savedState[CARDS] = ArrayList(answers.map { it.card.id.value })
            savedState[ANSWERS] = ArrayList(answers.map { it.selected.sorted().joinToString(",") })
            savedState[CURRENT] =
                answers
                    .getOrNull(position)
                    ?.card
                    ?.id
                    ?.value
            savedState[POSITION] = position
        }

        private fun show() {
            mutableState.value = state()
        }

        private fun state(): ExamUiState =
            if (savedState.get<Boolean>(SUBMITTED) == true) {
                ExamUiState.Result(deckTitle, scoreExam(answers), passPercent)
            } else {
                Answering(deckTitle, answers[position], position, answers.size, answers.count { !it.answered })
            }

        /** The saved selection, limited to the card's options (it may have changed with a deck update). */
        private fun decode(
            answer: String?,
            card: Card,
        ): Set<Int> {
            val options = (card.content as? MultipleChoice)?.options?.indices ?: return emptySet()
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
            const val CURRENT = "exam.current"
            const val SUBMITTED = "exam.submitted"
        }
    }
