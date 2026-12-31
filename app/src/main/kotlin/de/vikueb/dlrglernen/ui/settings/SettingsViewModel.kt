package de.vikueb.dlrglernen.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.di.InstalledVersion
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSettings
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.domain.ai.OnDeviceModels
import de.vikueb.dlrglernen.domain.ai.selection
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.domain.settings.AnswerSettings
import de.vikueb.dlrglernen.domain.settings.AppearanceSettings
import de.vikueb.dlrglernen.domain.settings.ThemeMode
import de.vikueb.dlrglernen.domain.update.AppUpdates
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import de.vikueb.dlrglernen.domain.update.available
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.flow.Flow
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

/**
 * What the settings overview shows: the active [provider] with its [model] tier and, per provider, only the suffix of
 * the stored key ([keySuffixes], absent without a key), never a key; the on-device model ([onDevice]); the design
 * ([themeMode]) and how cards are answered ([answerInput]). [notice] is shown once.
 */
data class SettingsUiState(
    val provider: AiProvider = AiProvider.DEFAULT,
    val keySuffixes: Map<AiProvider, String> = emptyMap(),
    val model: AiModelChoice = AiModelChoice.DEFAULT,
    val chatCount: Int = 0,
    val notice: SettingsNotice? = null,
    val themeMode: ThemeMode = ThemeMode.DEFAULT,
    val answerInput: AnswerInput = AnswerInput.DEFAULT,
    /** Where the on-device model stands; null while unknown. */
    val onDevice: OnDeviceModelState? = null,
    /** Whether the app asks GitHub for new versions (F.23). */
    val updateCheck: Boolean = false,
    /** A release newer than the installed app; null if none is known. */
    val update: ReleaseVersion? = null,
) {
    /** The suffix of the active provider's key. */
    val keySuffix: String? get() = keySuffixes[provider]
}

/** One-off messages, shown once as a snackbar. */
enum class SettingsNotice { CHATS_DELETED, DELETE_FAILED }

/** What the settings overview can ask its view model to do. */
interface SettingsActions {
    fun selectProvider(provider: AiProvider)

    /** Stores [choice] for the active provider. */
    fun selectModel(choice: AiModelChoice)

    fun deleteAllChats()

    fun selectThemeMode(mode: ThemeMode)

    fun selectAnswerInput(input: AnswerInput)

    /** Turns asking GitHub for new versions on (checks at once if due) or off. */
    fun setUpdateCheck(on: Boolean)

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
        private val appearance: AppearanceSettings,
        private val answers: AnswerSettings,
        onDeviceModels: OnDeviceModels,
        private val updates: AppUpdates,
        @InstalledVersion installed: ReleaseVersion,
    ) : ViewModel(),
        SettingsActions {
        private val chatCount =
            chats.observeChatCount().catch {
                Timber.e(it, "Cannot count the chats")
                emit(0)
            }

        private val keySuffixes: Flow<Map<AiProvider, String>> =
            combine(AiProvider.entries.map { provider -> secretStore.keySuffix(provider) }) { suffixes ->
                AiProvider.entries
                    .zip(suffixes)
                    .mapNotNull { (provider, suffix) -> suffix?.let { provider to it } }
                    .toMap()
            }

        private val notice = MutableStateFlow<SettingsNotice?>(null)

        private val ai =
            combine(
                aiSettings.selection(),
                keySuffixes,
                onDeviceModels.state.map<OnDeviceModelState, OnDeviceModelState?> { it }.catch {
                    Timber.e(it, "Cannot read the on-device model")
                    emit(null)
                },
            ) { selection, suffixes, onDevice -> Triple(selection, suffixes, onDevice) }

        private val update =
            combine(updates.check, updates.available(installed)) { check, available ->
                (check == UpdateCheck.ON) to
                    available
            }

        private val choices =
            combine(
                appearance.themeMode.catch { emit(ThemeMode.DEFAULT) },
                answers.answerInput.catch {
                    Timber.e(it, "Cannot read how to answer")
                    emit(null)
                },
            ) { themeMode, answerInput -> themeMode to (answerInput ?: AnswerInput.DEFAULT) }

        val state: StateFlow<SettingsUiState> =
            combine(
                ai,
                chatCount,
                notice,
                choices,
                update,
            ) { (selection, suffixes, onDevice), chatCount, notice, (themeMode, answerInput), (updateCheck, available) ->
                SettingsUiState(
                    selection.provider,
                    suffixes,
                    selection.model,
                    chatCount,
                    notice,
                    themeMode,
                    answerInput,
                    onDevice,
                    updateCheck,
                    available,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsUiState())

        override fun selectProvider(provider: AiProvider) {
            viewModelScope.launch {
                suspendRunCatching { aiSettings.setProvider(provider) }.onFailure { Timber.e(it, "Cannot store the provider") }
            }
        }

        override fun selectModel(choice: AiModelChoice) {
            viewModelScope.launch {
                suspendRunCatching { aiSettings.setModel(aiSettings.provider.first(), choice) }
                    .onFailure { Timber.e(it, "Cannot store the model") }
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

        override fun selectThemeMode(mode: ThemeMode) {
            viewModelScope.launch {
                suspendRunCatching { appearance.setThemeMode(mode) }.onFailure { Timber.e(it, "Cannot store the design") }
            }
        }

        override fun selectAnswerInput(input: AnswerInput) {
            viewModelScope.launch {
                suspendRunCatching { answers.setAnswerInput(input) }.onFailure { Timber.e(it, "Cannot store how to answer") }
            }
        }

        override fun setUpdateCheck(on: Boolean) {
            viewModelScope.launch {
                suspendRunCatching {
                    updates.setCheck(if (on) UpdateCheck.ON else UpdateCheck.OFF)
                    if (on) updates.checkIfDue()
                }.onFailure { Timber.e(it, "Cannot store the update choice") }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
