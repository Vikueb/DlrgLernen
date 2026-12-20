package de.vikueb.dlrglernen.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiSettings
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.security.SecretStore
import de.vikueb.dlrglernen.util.suspendRunCatching
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/** What the settings overview shows: only the suffix of the stored key, never the key. */
data class SettingsUiState(
    val keySuffix: String? = null,
    val model: AiModelChoice = AiModelChoice.DEFAULT,
    val chatCount: Int = 0,
)

/** What the settings overview can ask its view model to do. */
interface SettingsActions {
    fun selectModel(choice: AiModelChoice)

    fun deleteAllChats()
}

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        secretStore: SecretStore,
        private val aiSettings: AiSettings,
        private val chats: ChatRepository,
    ) : ViewModel(),
        SettingsActions {
        private val chatCount =
            chats.observeChatCount().catch {
                Timber.e(it, "Cannot count the chats")
                emit(0)
            }

        val state: StateFlow<SettingsUiState> =
            combine(secretStore.keySuffix(), aiSettings.model, chatCount, ::SettingsUiState)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsUiState())

        override fun selectModel(choice: AiModelChoice) {
            viewModelScope.launch {
                suspendRunCatching { aiSettings.setModel(choice) }.onFailure { Timber.e(it, "Cannot store the model") }
            }
        }

        override fun deleteAllChats() {
            viewModelScope.launch {
                suspendRunCatching { chats.clearAll() }.onFailure { Timber.e(it, "Cannot delete the chats") }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
