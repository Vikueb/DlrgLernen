package de.vikueb.dlrglernen.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.ai.ApiKeyVerifier
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSettings
import de.vikueb.dlrglernen.domain.ai.GeminiConsent
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/** What the API key screen can ask its view model to do. Keys only pass through; they are never kept. */
interface ApiKeyActions {
    /** Stores [key] only if the provider accepts it. */
    fun verifyAndSave(key: ApiKey)

    /** Stores [key] without a check, e.g. offline. */
    fun saveUnchecked(key: ApiKey)

    /** Checks the stored key again. */
    fun verifyStored()

    /** The entry was edited: its error no longer applies. */
    fun entryEdited()

    fun startReplacing()

    fun cancelReplacing()

    fun delete()

    fun messageShown()

    /** The Gemini terms box was ticked or cleared; only saving a key records the confirmation. */
    fun acceptTerms(accepted: Boolean)
}

/**
 * The active provider's stored key (only its suffix) and the entry of a new one. The stored key's check result is
 * only known for this screen's lifetime. The provider cannot change while the screen is shown (it is chosen in the
 * settings overview), so each action reads it once.
 */
@OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
@HiltViewModel
class ApiKeyViewModel
    @Inject
    constructor(
        private val secretStore: SecretStore,
        private val aiSettings: AiSettings,
        private val verifier: ApiKeyVerifier,
        private val clipboard: ClipboardScrubber,
        private val geminiConsent: GeminiConsent,
    ) : ViewModel(),
        ApiKeyActions {
        private val reloads = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        private val providers = aiSettings.provider.catch { emit(AiProvider.DEFAULT) }
        private val local = MutableStateFlow(ApiKeyUiState())

        val state: StateFlow<ApiKeyUiState> =
            providers
                .flatMapLatest { provider ->
                    combine(secretStore.keySuffix(provider, reloads), local, termsConfirmed(provider)) { suffix, local, confirmed ->
                        local.copy(provider = provider, keySuffix = suffix, loading = false, termsRequired = !confirmed)
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ApiKeyUiState())

        override fun verifyAndSave(key: ApiKey) {
            if (local.value.entry == KeyEntry.Verifying) return
            viewModelScope.launch {
                if (!mayStore()) return@launch
                local.update { it.copy(entry = KeyEntry.Verifying) }
                when (val error = check(key)) {
                    null -> save(key, StoredKeyCheck.VALID)

                    // A restricted key may work without being allowed to run the check: stored, but unchecked.
                    AiError.CheckNotAllowed -> save(key, StoredKeyCheck.UNCHECKED, ApiKeyMessage.CHECK_NOT_ALLOWED)

                    else -> local.update { it.copy(entry = KeyEntry.Failed(EntryError.of(error))) }
                }
            }
        }

        override fun saveUnchecked(key: ApiKey) {
            viewModelScope.launch { if (mayStore()) save(key, StoredKeyCheck.UNCHECKED) }
        }

        override fun verifyStored() {
            if (local.value.check == StoredKeyCheck.VERIFYING) return
            local.update { it.copy(check = StoredKeyCheck.VERIFYING) }
            viewModelScope.launch {
                val key = suspendRunCatching { secretStore.apiKey(provider()) }.getOrNull()
                val error = key?.let { check(it) }
                local.update {
                    when {
                        key == null -> {
                            it.copy(check = StoredKeyCheck.UNCHECKED)
                        }

                        error == null -> {
                            it.copy(check = StoredKeyCheck.VALID)
                        }

                        error == AiError.CheckNotAllowed -> {
                            it.copy(
                                check = StoredKeyCheck.UNCHECKED,
                                message = ApiKeyMessage.CHECK_NOT_ALLOWED,
                            )
                        }

                        EntryError.of(error) == EntryError.REJECTED -> {
                            it.copy(check = StoredKeyCheck.INVALID)
                        }

                        error == AiError.Offline -> {
                            it.copy(check = StoredKeyCheck.UNCHECKED, message = ApiKeyMessage.CHECK_FAILED_NETWORK)
                        }

                        else -> {
                            it.copy(check = StoredKeyCheck.UNCHECKED, message = ApiKeyMessage.CHECK_FAILED_SERVER)
                        }
                    }
                }
            }
        }

        override fun entryEdited() = local.update { if (it.entry is KeyEntry.Failed) it.copy(entry = KeyEntry.Idle) else it }

        override fun startReplacing() = local.update { it.copy(replacing = true) }

        override fun cancelReplacing() = local.update { it.copy(replacing = false, entry = KeyEntry.Idle) }

        override fun delete() {
            viewModelScope.launch {
                val provider = provider()
                suspendRunCatching { secretStore.clearApiKey(provider) }
                    .onSuccess {
                        // A new key confirms the terms again.
                        if (provider == AiProvider.GEMINI) suspendRunCatching { geminiConsent.clear() }
                        local.value = ApiKeyUiState(message = ApiKeyMessage.DELETED)
                        reloads.emit(Unit)
                    }.onFailure { Timber.e(it, "Cannot delete the API key") }
            }
        }

        override fun messageShown() = local.update { it.copy(message = null) }

        override fun acceptTerms(accepted: Boolean) = local.update { it.copy(termsAccepted = accepted) }

        /** Whether [provider]'s terms need no (more) confirmation: only Gemini's do, until confirmed. */
        private fun termsConfirmed(provider: AiProvider): Flow<Boolean> =
            if (provider == AiProvider.GEMINI) geminiConsent.confirmed.catch { emit(false) } else flowOf(true)

        /** A key may be stored once the provider's terms are confirmed or ticked. */
        private suspend fun mayStore(): Boolean = local.value.termsAccepted || termsConfirmed(provider()).first()

        private suspend fun provider(): AiProvider = providers.first()

        private suspend fun check(key: ApiKey): AiError? =
            suspendRunCatching {
                verifier.verify(
                    provider(),
                    key,
                )
            }.getOrElse { AiError.Unknown }

        /** Stores [key] as [check]ed; [note] (e.g. why it is unchecked) goes before the note on the cleared clipboard. */
        private suspend fun save(
            key: ApiKey,
            check: StoredKeyCheck,
            note: ApiKeyMessage? = null,
        ) {
            suspendRunCatching { secretStore.saveApiKey(provider(), key) }
                .onSuccess {
                    if (local.value.termsAccepted && provider() == AiProvider.GEMINI) {
                        suspendRunCatching { geminiConsent.confirm() }.onFailure { Timber.e(it, "Cannot store the terms confirmation") }
                    }
                    val cleared = clearClipboard(key)
                    val message = note ?: if (cleared) ApiKeyMessage.CLIPBOARD_CLEARED else null
                    local.update { it.copy(check = check, entry = KeyEntry.Idle, replacing = false, message = message ?: it.message) }
                    reloads.emit(Unit)
                }.onFailure {
                    Timber.e(it, "Cannot store the API key")
                    local.update { it.copy(entry = KeyEntry.Failed(EntryError.SAVE_FAILED)) }
                }
        }

        /** A key pasted from the clipboard should not stay there for any other app to read. */
        private fun clearClipboard(key: ApiKey): Boolean =
            runCatching { clipboard.clearIfHolds(key.value) }
                .onFailure { Timber.w(it, "Cannot clear the clipboard") }
                .getOrDefault(false)

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
