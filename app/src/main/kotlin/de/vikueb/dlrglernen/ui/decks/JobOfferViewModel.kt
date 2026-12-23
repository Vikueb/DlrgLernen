package de.vikueb.dlrglernen.ui.decks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.generation.GenerationJobStore
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/** The interrupted card generation the deck list offers to continue (F.13). */
@HiltViewModel
class JobOfferViewModel
    @Inject
    constructor(
        private val jobs: GenerationJobStore,
    ) : ViewModel() {
        val job: StateFlow<JobSummary?> =
            jobs
                .observe()
                .catch {
                    // Without it the decks still work; only the offer is missing.
                    Timber.e(it, "Cannot read the generation job")
                    emit(null)
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

        fun discard() {
            viewModelScope.launch { suspendRunCatching { jobs.discard() }.onFailure { Timber.e(it, "Cannot discard the generation job") } }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
