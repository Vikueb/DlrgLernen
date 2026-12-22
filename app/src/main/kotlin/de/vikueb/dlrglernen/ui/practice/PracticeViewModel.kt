package de.vikueb.dlrglernen.ui.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.practice.PracticeSession
import de.vikueb.dlrglernen.domain.practice.practiceOrder
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.repository.summary
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.domain.session.multipleChoiceOnly
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.ui.practice.PracticeUiState.Practicing
import de.vikueb.dlrglernen.ui.study.StudyPhase
import de.vikueb.dlrglernen.ui.study.observeCardsWithChat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

/** What the practice screen can ask its view model to do. */
interface PracticeActions {
    fun reveal()

    fun toggle(option: Int)

    /** Self-assessment of a question-answer card after turning it over. */
    fun answer(knew: Boolean)

    /** Moves on after a checked multiple-choice card, which is assessed automatically. */
    fun next()

    fun nextRound()
}

/**
 * Free practice („Trotzdem üben“): the cards in practice order (or exactly [cardIds], e.g. the wrong answers of an
 * exam), in rounds; it never saves a review, so the schedule and the statistics stay untouched. [multipleChoiceOnly]
 * is the filter „Nur Multiple Choice“.
 */
@HiltViewModel(assistedFactory = PracticeViewModel.Factory::class)
class PracticeViewModel
    @AssistedInject
    constructor(
        @Assisted deckId: String,
        @Assisted private val multipleChoiceOnly: Boolean,
        @Assisted private val cardIds: List<CardId>,
        private val decks: DeckRepository,
        private val reviews: ReviewRepository,
        private val chats: ChatRepository,
    ) : ViewModel(),
        PracticeActions {
        @AssistedFactory
        interface Factory {
            fun create(
                deckId: String,
                multipleChoiceOnly: Boolean,
                cardIds: List<CardId>,
            ): PracticeViewModel
        }

        private val requestedDeck = DeckId.parseOrNull(deckId)

        private val mutableState = MutableStateFlow<PracticeUiState>(PracticeUiState.Loading)
        val state: StateFlow<PracticeUiState> = mutableState.asStateFlow()

        private var deckTitle = ""
        private var cards: Map<CardId, Card> = emptyMap()
        private var session = PracticeSession.start(emptyList())
        private var cardsWithChat = emptySet<CardId>()

        init {
            viewModelScope.launch { load() }
            observeCardsWithChat(chats, requestedDeck) { cards ->
                cardsWithChat = cards
                updatePracticing { it.copy(hasChat = it.card.id in cards) }
            }
        }

        override fun reveal() = updatePracticing { it.copy(phase = it.phase.reveal()) }

        override fun toggle(option: Int) = updatePracticing { it.copy(phase = it.phase.toggle(option, it.card.content)) }

        override fun answer(knew: Boolean) {
            val practicing = mutableState.value as? Practicing ?: return
            if (practicing.phase == StudyPhase.Answer) move(knew)
        }

        override fun next() {
            val practicing = mutableState.value as? Practicing ?: return
            val checked = practicing.phase as? StudyPhase.Checked ?: return
            val content = practicing.card.content as? MultipleChoice ?: return
            move(knew = content.isAnsweredBy(checked.selected))
        }

        override fun nextRound() {
            val finished = mutableState.value as? PracticeUiState.RoundFinished ?: return
            if (!finished.hasMore) return
            session = session.nextRound()
            show()
        }

        private fun move(knew: Boolean) {
            session = session.answer(knew)
            show()
        }

        private suspend fun load() {
            suspendRunCatching {
                val summary = decks.summary(requestedDeck)
                if (summary == null) {
                    mutableState.value = PracticeUiState.NotFound
                    return@suspendRunCatching
                }
                deckTitle = summary.title
                val items = reviews.studyItems(summary.id).let { if (multipleChoiceOnly) it.multipleChoiceOnly() else it }
                val ordered = if (cardIds.isEmpty()) practiceOrder(items) else given(items)
                cards = ordered.associate { it.card.id to it.card }
                session = PracticeSession.start(ordered.map { it.card.id })
                show()
            }.onFailure {
                Timber.e(it, "Cannot load the practice")
                mutableState.value = PracticeUiState.LoadFailed
            }
        }

        /** The active cards among [cardIds], in that order; deleted or archived ones are left out. */
        private fun given(items: List<StudyItem>): List<StudyItem> {
            val active = items.filterNot { it.card.archived }.associateBy { it.card.id }
            return cardIds.distinct().mapNotNull(active::get)
        }

        private fun show() {
            val id = session.current
            mutableState.value =
                if (id == null) {
                    PracticeUiState.RoundFinished(deckTitle, session.knownFirstTry, session.firstTries, session.hasMoreRounds)
                } else {
                    val card = cards.getValue(id)
                    Practicing(
                        deckTitle = deckTitle,
                        card = card,
                        phase = StudyPhase.start(card.content),
                        position = session.position,
                        roundSize = session.roundSize,
                        retry = session.isRetry,
                        hasChat = id in cardsWithChat,
                    )
                }
        }

        private fun updatePracticing(change: (Practicing) -> Practicing) =
            mutableState.update { if (it is Practicing) change(it) else it }
    }
