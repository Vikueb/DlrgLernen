package de.vikueb.dlrglernen.ui.study

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.fsrs.FsrsScheduler
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.repository.summary
import de.vikueb.dlrglernen.domain.session.AnswerTimer
import de.vikueb.dlrglernen.domain.session.DailyLimits
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.domain.session.answerRating
import de.vikueb.dlrglernen.domain.session.multipleChoiceOnly
import de.vikueb.dlrglernen.domain.session.planStudySession
import de.vikueb.dlrglernen.domain.session.startOfDay
import de.vikueb.dlrglernen.domain.session.startOfNextDay
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.format.NextDue
import de.vikueb.dlrglernen.ui.study.StudyUiState.Studying
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Clock
import java.time.Duration
import kotlin.time.toKotlinDuration

/**
 * One study session of a deck: shows the next card of the plan, saves each answer right away and plans again, so
 * short learning steps come back within the session. Leaving loses nothing: an unanswered card simply stays due.
 * The last answer can be undone.
 * With [multipleChoiceOnly] only the multiple-choice cards are planned; the others simply stay due.
 */
@HiltViewModel(assistedFactory = StudyViewModel.Factory::class)
class StudyViewModel
    @AssistedInject
    constructor(
        @Assisted deckId: String,
        @Assisted private val multipleChoiceOnly: Boolean,
        private val decks: DeckRepository,
        private val reviews: ReviewRepository,
        private val chats: ChatRepository,
        private val scheduler: FsrsScheduler,
        private val clock: Clock,
    ) : ViewModel(),
        StudyActions {
        /** Takes the route's raw id (a value class would break Dagger's generated names); validated here. */
        @AssistedFactory
        interface Factory {
            fun create(
                deckId: String,
                multipleChoiceOnly: Boolean,
            ): StudyViewModel
        }

        /** Null for an invalid route id: shown as not found, so nothing below [load] is reached. */
        private val requestedDeck = DeckId.parseOrNull(deckId)
        private val deckId get() = checkNotNull(requestedDeck) { "the deck was not found" }

        private val mutableState = MutableStateFlow<StudyUiState>(StudyUiState.Loading)
        val state: StateFlow<StudyUiState> = mutableState.asStateFlow()

        private val limits = DailyLimits()
        private var items: List<StudyItem> = emptyList()

        /** With the filter: the cards it leaves out; they are not studied, so their states do not change. */
        private var otherItems: List<StudyItem> = emptyList()
        private var current: StudyItem? = null
        private var reviewed = 0
        private val reviewedCards = mutableSetOf<CardId>()
        private var failedSaves = 0
        private val timer = AnswerTimer(clock)
        private var undoable: Answered? = null
        private var answers = 0
        private var cardsWithChat = emptySet<CardId>()

        init {
            viewModelScope.launch { load() }
            observeCardsWithChat(chats, requestedDeck) { cards ->
                cardsWithChat = cards
                updateStudying { it.copy(hasChat = it.card.id in cards) }
            }
        }

        override fun reveal() {
            val item = current ?: return
            updateStudying {
                val phase = it.phase.reveal()
                if (it.phase.revealed || !phase.revealed) return@updateStudying it
                // Turned back and revealed again: the first look at the answer counts.
                val thinkingTime = if (it.answerSeen) it.thinkingTime else timer.elapsed()
                it.copy(phase = phase, thinkingTime = thinkingTime, intervals = intervals(item, thinkingTime), answerSeen = true)
            }
        }

        override fun hide() = updateStudying { if (it.saving) it else it.copy(phase = it.phase.hide()) }

        override fun toggle(option: Int) = updateStudying { it.copy(phase = it.phase.toggle(option, it.card.content)) }

        override fun answer(knew: Boolean) {
            val studying = mutableState.value as? Studying ?: return
            val item = current ?: return
            if (studying.saving || !studying.phase.revealed || (knew && !studying.canBeKnown)) return
            val shown = studying.copy(failedSave = null, lastAnswer = null)
            mutableState.value = shown.copy(saving = true)
            viewModelScope.launch {
                val result = scheduler.review(item.review, answerRating(knew, studying.thinkingTime), clock.instant())
                suspendRunCatching { reviews.saveReview(deckId, item.card.id, result) }.onFailure {
                    Timber.e(it, "Cannot save a review")
                    mutableState.value = shown.copy(failedSave = FailedSave(knew, ++failedSaves))
                    return@launch
                }
                replaceItem(item.copy(review = result.state))
                reviewed++
                undoable = Answered(item, shown, firstInSession = reviewedCards.add(item.card.id))
                guarded { showNext(studying.deckTitle, LastAnswer(knew, ++answers)) }
            }
        }

        override fun undo() {
            val last = mutableState.value.lastAnswer ?: return
            val answered = undoable ?: return
            offerUndo(null)
            updateStudying { it.copy(saving = true) }
            viewModelScope.launch {
                val cardId = answered.item.card.id
                suspendRunCatching { reviews.undoLastReview(deckId, cardId, answered.item.review) }.onFailure {
                    Timber.e(it, "Cannot undo a review")
                    updateStudying { studying -> studying.copy(saving = false) }
                    offerUndo(LastAnswer(last.knew, ++answers, undoFailed = true))
                    return@launch
                }
                undoable = null
                replaceItem(answered.item)
                reviewed--
                if (answered.firstInSession) reviewedCards -= cardId
                current = answered.item
                mutableState.value = answered.studying.copy(hasChat = cardId in cardsWithChat)
            }
        }

        /** The offer to undo the last answer is over. */
        override fun lastAnswerShown() = offerUndo(null)

        override fun questionVisible() = timer.resume()

        override fun questionHidden() = timer.pause()

        /** The save-failure message was shown. */
        override fun saveErrorShown() = updateStudying { it.copy(failedSave = null) }

        private suspend fun load() =
            guarded {
                val summary = decks.summary(requestedDeck)
                if (summary == null) {
                    mutableState.value = StudyUiState.NotFound
                } else {
                    val all = reviews.studyItems(deckId)
                    items = if (multipleChoiceOnly) all.multipleChoiceOnly() else all
                    otherItems = if (multipleChoiceOnly) all - items.toSet() else emptyList()
                    showNext(summary.title)
                }
            }

        private suspend fun showNext(
            deckTitle: String,
            lastAnswer: LastAnswer? = null,
        ) {
            timer.start()
            val now = clock.instant()
            val studied = reviews.studiedSince(deckId, startOfDay(now, clock.zone))

            fun plan(of: List<StudyItem>) = planStudySession(of, now, limits, studied, startOfNextDay = startOfNextDay(now, clock.zone))
            val session = plan(items)
            val next = session.next(now).also { current = it }
            mutableState.value =
                if (next == null) {
                    StudyUiState.Finished(
                        deckTitle,
                        reviewedCards.size,
                        NextDue.of(session.nextDue, now, clock.zone),
                        multipleChoiceOnly,
                        othersDue = plan(otherItems).items.isNotEmpty(),
                        lastAnswer = lastAnswer,
                    )
                } else {
                    Studying(
                        deckTitle = deckTitle,
                        card = next.card,
                        phase = StudyPhase.start(next.card.content),
                        reviewed = reviewed,
                        remaining = session.items.size,
                        hasChat = next.card.id in cardsWithChat,
                        multipleChoiceOnly = multipleChoiceOnly,
                        lastAnswer = lastAnswer,
                    )
                }
        }

        private fun intervals(
            item: StudyItem,
            thinkingTime: Duration,
        ): AnswerIntervals {
            val now = clock.instant()

            fun after(knew: Boolean): Interval {
                val due = scheduler.review(item.review, answerRating(knew, thinkingTime), now).state.due
                return Interval.of(Duration.between(now, due).toKotlinDuration())
            }
            return AnswerIntervals(notKnown = after(knew = false), known = after(knew = true))
        }

        private fun replaceItem(item: StudyItem) {
            items = items.map { if (it.card.id == item.card.id) item else it }
        }

        private fun offerUndo(answer: LastAnswer?) =
            mutableState.update {
                when (it) {
                    is Studying -> it.copy(lastAnswer = answer)
                    is StudyUiState.Finished -> it.copy(lastAnswer = answer)
                    else -> it
                }
            }

        private suspend fun guarded(block: suspend () -> Unit) {
            suspendRunCatching { block() }.onFailure {
                Timber.e(it, "Cannot load the study session")
                mutableState.value = StudyUiState.LoadFailed
            }
        }

        private fun updateStudying(change: (Studying) -> Studying) =
            mutableState.update { if (it is Studying) change(it) else it }

        /** An answered card with everything needed to show it again as [studying]. */
        private class Answered(
            val item: StudyItem,
            val studying: Studying,
            val firstInSession: Boolean,
        )
    }
