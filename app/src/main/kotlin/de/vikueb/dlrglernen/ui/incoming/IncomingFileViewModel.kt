package de.vikueb.dlrglernen.ui.incoming

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.generation.GenerationJobStore
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.ui.decks.DeckDocuments
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/** Why a received file is not opened. */
enum class IncomingProblem { NOT_SUPPORTED, UNREADABLE, DISCARD_FAILED }

/** The generation a new one would replace: there can only be one. */
sealed interface PendingJob {
    data object None : PendingJob

    data class Interrupted(
        val summary: JobSummary,
    ) : PendingJob

    /** The job store could not be read: there may be one. */
    data object Unknown : PendingJob
}

/** A deck a received document can join. */
data class IncomingDeck(
    val id: DeckId,
    val title: String,
)

/** A file received by „Öffnen mit“ or „Teilen“, on its way into the normal flows; null when there is none. */
sealed interface IncomingUiState {
    /** A deck file: the root opens the import with it. */
    data class OpenDeckFile(
        val uri: String,
    ) : IncomingUiState

    /** A document: create a deck from it or keep it as an "Unterlage"; with a [job], resume or discard that first. */
    data class ChooseAction(
        val uri: String,
        val job: PendingJob,
    ) : IncomingUiState

    /** Asks before the interrupted generation is discarded for the received document. */
    data object ConfirmDiscard : IncomingUiState

    /** The interrupted generation was discarded: the root opens the generation with the document. */
    data class OpenGenerate(
        val uri: String,
    ) : IncomingUiState

    /** The root opens the interrupted generation; the received document is not used. */
    data object OpenResume : IncomingUiState

    data class ChooseDeck(
        val decks: List<IncomingDeck>,
    ) : IncomingUiState

    data object Attaching : IncomingUiState

    /** The outcome of adding the document, worded like the deck list's snackbar. */
    data class Done(
        val message: DeckMessage,
    ) : IncomingUiState

    data class Problem(
        val problem: IncomingProblem,
    ) : IncomingUiState
}

/** What the dialogs for a received file can ask for. */
interface IncomingFileActions {
    fun chooseDeck()

    fun attach(deck: DeckId)

    /** Closes the question or result; also after the root opened the import or the generation. */
    fun dismiss()

    /** Continues the interrupted generation instead of using the received document. */
    fun resumeJob()

    /** Asks whether to discard the interrupted generation for the received document. */
    fun askDiscard()

    /** Discards the interrupted generation (after [askDiscard]) and opens the generation with the document. */
    fun discardAndCreate()

    fun cancelDiscard()
}

/**
 * Takes files other apps open or share with the app ([receive]) into the existing flows: deck files to the import,
 * documents to the generation or to a deck's "Unterlagen" (via [DeckDocuments], as from the deck menu). Nothing is
 * sent anywhere here. The URI and the step live in [savedState], so a question survives process death; the URI is
 * never logged.
 */
@HiltViewModel
class IncomingFileViewModel
    @Inject
    constructor(
        private val savedState: SavedStateHandle,
        private val classifier: IncomingFileClassifier,
        private val jobs: GenerationJobStore,
        private val decks: DeckRepository,
        private val documents: DeckDocuments,
    ) : ViewModel(),
        IncomingFileActions {
        private val mutableState = MutableStateFlow<IncomingUiState?>(null)
        val state: StateFlow<IncomingUiState?> = mutableState.asStateFlow()
        private var work: Job? = null

        init {
            val uri = savedState.get<String>(URI)
            when (savedState.get<String>(STEP)) {
                STEP_CHECK -> if (uri != null) check(uri)
                STEP_DECK -> if (uri != null) chooseDeck()
                STEP_DISCARD -> if (uri != null) mutableState.value = IncomingUiState.ConfirmDiscard
                STEP_OPEN_GENERATE -> if (uri != null) mutableState.value = IncomingUiState.OpenGenerate(uri)
            }
        }

        fun receive(intent: IncomingIntent) {
            when (intent) {
                IncomingIntent.None -> {
                    // The launcher: nothing to open.
                }

                IncomingIntent.Rejected -> {
                    clear()
                    mutableState.value = IncomingUiState.Problem(IncomingProblem.NOT_SUPPORTED)
                }

                is IncomingIntent.File -> {
                    check(intent.uri)
                }
            }
        }

        private fun check(uri: String) {
            remember(uri, STEP_CHECK)
            launch {
                mutableState.value =
                    when (classifier.classify(uri)) {
                        IncomingKind.DECK_FILE -> IncomingUiState.OpenDeckFile(uri)
                        IncomingKind.DOCUMENT -> IncomingUiState.ChooseAction(uri, pendingJob())
                        IncomingKind.UNSUPPORTED -> IncomingUiState.Problem(IncomingProblem.NOT_SUPPORTED)
                        IncomingKind.UNREADABLE -> IncomingUiState.Problem(IncomingProblem.UNREADABLE)
                    }
            }
        }

        /** An unreadable job store counts as a possible job: creating would replace it. */
        private suspend fun pendingJob(): PendingJob =
            suspendRunCatching { jobs.observe().first() }
                .onFailure { Timber.e(it, "Cannot read the generation job") }
                .fold({ summary -> summary?.let(PendingJob::Interrupted) ?: PendingJob.None }, { PendingJob.Unknown })

        override fun resumeJob() {
            work?.cancel()
            clear()
            mutableState.value = IncomingUiState.OpenResume
        }

        override fun askDiscard() {
            val uri = savedState.get<String>(URI) ?: return
            remember(uri, STEP_DISCARD)
            mutableState.value = IncomingUiState.ConfirmDiscard
        }

        override fun cancelDiscard() {
            savedState.get<String>(URI)?.let(::check)
        }

        override fun discardAndCreate() {
            val uri = savedState.get<String>(URI) ?: return
            if (mutableState.value != IncomingUiState.ConfirmDiscard) return
            launch {
                suspendRunCatching { jobs.discard() }.fold(
                    onSuccess = {
                        // Survives process death until the root opened the generation (and dismissed this).
                        remember(uri, STEP_OPEN_GENERATE)
                        mutableState.value = IncomingUiState.OpenGenerate(uri)
                    },
                    onFailure = {
                        Timber.e(it, "Cannot discard the generation job")
                        clear()
                        mutableState.value = IncomingUiState.Problem(IncomingProblem.DISCARD_FAILED)
                    },
                )
            }
        }

        override fun chooseDeck() {
            val uri = savedState.get<String>(URI) ?: return
            remember(uri, STEP_DECK)
            launch {
                val choices =
                    suspendRunCatching { decks.observeSummaries().first() }
                        .onFailure { Timber.e(it, "Cannot list the decks") }
                        .getOrDefault(emptyList())
                mutableState.value = IncomingUiState.ChooseDeck(choices.map { IncomingDeck(it.id, it.title) })
            }
        }

        override fun attach(deck: DeckId) {
            val uri = savedState.get<String>(URI) ?: return
            if (mutableState.value == IncomingUiState.Attaching) return
            mutableState.value = IncomingUiState.Attaching
            launch {
                mutableState.value = IncomingUiState.Done(documents.add(deck, uri))
                clear()
            }
        }

        override fun dismiss() {
            work?.cancel()
            clear()
            mutableState.value = null
        }

        private fun launch(block: suspend () -> Unit) {
            work?.cancel()
            work = viewModelScope.launch { block() }
        }

        private fun remember(
            uri: String,
            step: String,
        ) {
            savedState[URI] = uri
            savedState[STEP] = step
        }

        private fun clear() {
            savedState.remove<String>(URI)
            savedState.remove<String>(STEP)
        }

        private companion object {
            const val URI = "incoming.uri"
            const val STEP = "incoming.step"
            const val STEP_CHECK = "check"
            const val STEP_DECK = "deck"
            const val STEP_DISCARD = "discard"
            const val STEP_OPEN_GENERATE = "open-generate"
        }
    }
