package de.vikueb.dlrglernen.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiSettings
import de.vikueb.dlrglernen.domain.ai.selection
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/** What the settings overview shows: only the suffix of the stored key, never the key. [notice] is shown once. */
data class SettingsUiState(
    val keySuffix: String? = null,
    val model: AiModelChoice = AiModelChoice.DEFAULT,
    val chatCount: Int = 0,
    val notice: SettingsNotice? = null,
)

/** One-off messages, shown once as a snackbar. */
enum class SettingsNotice { CHATS_DELETED, DELETE_FAILED }

/** What the settings overview can ask its view model to do. */
interface SettingsActions {
    fun selectModel(choice: AiModelChoice)

    fun deleteAllChats()

    /** The [SettingsUiState.notice] was shown. */
    fun noticeShown()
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

        private val notice = MutableStateFlow<SettingsNotice?>(null)

        val state: StateFlow<SettingsUiState> =
            combine(secretStore.keySuffix(), aiSettings.selection().map { it.model }, chatCount, notice, ::SettingsUiState)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsUiState())

        override fun selectModel(choice: AiModelChoice) {
            viewModelScope.launch {
                suspendRunCatching {
                    aiSettings.setModel(
                        aiSettings.provider.first(),
                        choice,
                    )
                }.onFailure { Timber.e(it, "Cannot store the model") }
            }
        }

        override fun deleteAllChats() {
            viewModelScope.launch {
                val deleted = suspendRunCatching { chats.clearAll() }.onFailure { Timber.e(it, "Cannot delete the chats") }.isSuccess
                notice.value = if (deleted) SettingsNotice.CHATS_DELETED else SettingsNotice.DELETE_FAILED
            }
        }

        override fun noticeShown() {
            notice.value = null
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
