package de.vikueb.dlrglernen.ui.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.ai.AiSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Whether „Aus Dokument erstellen“ can start with the chosen provider, and if not, why. */
enum class GenerationAccess {
    AVAILABLE,

    /** A cloud provider without a stored key. */
    NEEDS_KEY,

    /** The chosen provider cannot create decks (the on-device model). */
    NOT_WITH_PROVIDER,
}

/** [GenerationAccess] for the entry points of the generation, so they say why it is missing before it is opened. */
@HiltViewModel
class GenerationAccessViewModel
    @Inject
    constructor(
        settings: AiSettings,
        access: AiAccess,
    ) : ViewModel() {
        @OptIn(ExperimentalCoroutinesApi::class)
        val state: StateFlow<GenerationAccess> =
            settings.provider
                .flatMapLatest { provider ->
                    if (!provider.capabilities.deckGeneration) {
                        flowOf(GenerationAccess.NOT_WITH_PROVIDER)
                    } else {
                        access.readiness(provider).map { if (it.ready) GenerationAccess.AVAILABLE else GenerationAccess.NEEDS_KEY }
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), GenerationAccess.AVAILABLE)
    }

private const val STOP_TIMEOUT_MS = 5_000L
