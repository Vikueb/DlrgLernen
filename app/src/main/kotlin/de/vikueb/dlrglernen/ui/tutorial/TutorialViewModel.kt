package de.vikueb.dlrglernen.ui.tutorial

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.tutorial.TutorialProgress
import de.vikueb.dlrglernen.domain.tutorial.TutorialStatus
import de.vikueb.dlrglernen.domain.update.AppUpdates
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import de.vikueb.dlrglernen.domain.update.answer
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/** The tutorial over the app (F.31). */
sealed interface TutorialState {
    /** Not known yet whether it comes: nothing else may ask the user something meanwhile. */
    data object Undecided : TutorialState

    data object Hidden : TutorialState

    /** At [stop]; the rest is what the app really has stored by now. */
    data class Showing(
        val stop: TutorialStop,
        val hasDecks: Boolean = false,
        val updateCheck: UpdateCheck = UpdateCheck.UNDECIDED,
    ) : TutorialState
}

/** What the tutorial can do. */
interface TutorialActions {
    /** Goes to [stop], also to start it again. */
    fun show(stop: TutorialStop)

    /** Finished or skipped: it does not come by itself again. */
    fun finish()

    fun answerUpdateCheck(check: Boolean)
}

/**
 * Whether the tutorial shows, and where it is. It comes by itself only in a new installation, until finished or
 * skipped; the stop survives a recreated process, but a new start begins at the first one.
 */
@HiltViewModel
class TutorialViewModel
    @Inject
    constructor(
        private val savedState: SavedStateHandle,
        private val progress: TutorialProgress,
        private val decks: DeckRepository,
        private val updates: AppUpdates,
    ) : ViewModel(),
        TutorialActions {
        private val stop = savedState.getStateFlow<TutorialStop?>(STOP, null)
        private val decided = savedState.getStateFlow(DECIDED, false)

        @OptIn(ExperimentalCoroutinesApi::class)
        val state: StateFlow<TutorialState> =
            combine(decided, stop, ::Pair)
                .flatMapLatest { (decided, stop) ->
                    when {
                        stop != null -> showing(stop)
                        decided -> flowOf(TutorialState.Hidden)
                        else -> flowOf(TutorialState.Undecided)
                    }
                }.stateIn(viewModelScope, SharingStarted.Eagerly, TutorialState.Undecided)

        private fun showing(stop: TutorialStop): Flow<TutorialState> =
            combine(
                decks.observeSummaries().map { it.isNotEmpty() }.catch {
                    Timber.e(it, "Cannot read the decks for the tutorial")
                    emit(false)
                },
                updates.check,
            ) { hasDecks, check -> TutorialState.Showing(stop, hasDecks, check) }

        /** Decides once per start whether the tutorial comes: not over a file opened with the app ([fromLauncher]). */
        fun decide(fromLauncher: Boolean) {
            if (decided.value) return
            viewModelScope.launch {
                val pending =
                    suspendRunCatching { status() == TutorialStatus.PENDING }
                        .onFailure { Timber.e(it, "Cannot decide about the tutorial") }
                        .getOrDefault(false)
                if (pending && fromLauncher) savedState[STOP] = TutorialStop.WELCOME
                savedState[DECIDED] = true
            }
        }

        /** The stored status; the first start with this version stores it, so decks added later do not change it. */
        private suspend fun status(): TutorialStatus =
            progress.status.first() ?: run {
                val inUse = updates.check.first() != UpdateCheck.UNDECIDED || decks.observeSummaries().first().isNotEmpty()
                (if (inUse) TutorialStatus.DONE else TutorialStatus.PENDING).also { progress.setStatus(it) }
            }

        override fun show(stop: TutorialStop) {
            savedState[STOP] = stop
        }

        override fun finish() {
            savedState[STOP] = null
            viewModelScope.launch {
                suspendRunCatching { progress.setStatus(TutorialStatus.DONE) }
                    .onFailure { Timber.e(it, "Cannot store that the tutorial is done") }
            }
        }

        override fun answerUpdateCheck(check: Boolean) {
            viewModelScope.launch {
                suspendRunCatching { updates.answer(check) }.onFailure { Timber.e(it, "Cannot store the update choice") }
            }
        }

        private companion object {
            const val STOP = "tutorial_stop"
            const val DECIDED = "tutorial_decided"
        }
    }
