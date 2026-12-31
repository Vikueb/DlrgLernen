package de.vikueb.dlrglernen.ui.study

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.domain.settings.AnswerSettings
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/** How cards are answered now; [ask]: the learner has not chosen yet and is asked at the first revealed card. */
data class AnswerInputState(
    val input: AnswerInput = AnswerInput.DEFAULT,
    val ask: Boolean = false,
)

/** The answer input of a study or practice session, with the one-time question. */
@HiltViewModel
class AnswerInputViewModel
    @Inject
    constructor(
        private val settings: AnswerSettings,
    ) : ViewModel() {
        /** The choice if it could not be stored: it applies to this session, so nobody is asked twice in it. */
        private val unsaved = MutableStateFlow<AnswerInput?>(null)

        val state: StateFlow<AnswerInputState> =
            combine(settings.answerInput, unsaved) { stored, unsaved ->
                val chosen = stored ?: unsaved
                AnswerInputState(chosen ?: AnswerInput.DEFAULT, ask = chosen == null)
            }.catch {
                Timber.e(it, "Cannot read how to answer")
                emit(AnswerInputState())
            }.stateIn(viewModelScope, SharingStarted.Eagerly, AnswerInputState())

        fun choose(input: AnswerInput) {
            viewModelScope.launch {
                suspendRunCatching { settings.setAnswerInput(input) }.onFailure {
                    Timber.e(it, "Cannot store how to answer")
                    unsaved.value = input
                }
            }
        }
    }
