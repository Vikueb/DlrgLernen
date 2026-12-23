package de.vikueb.dlrglernen.ui.settings

import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiProvider

/**
 * The API key screen for [provider]. Holds only the last characters of the stored key ([keySuffix], null without
 * one), never a key. The entry is shown without a stored key or while [replacing] it. [termsRequired]: the
 * provider's terms (Gemini's) are not confirmed yet, so a key is stored only once [termsAccepted] is ticked.
 */
data class ApiKeyUiState(
    val provider: AiProvider = AiProvider.DEFAULT,
    val keySuffix: String? = null,
    val check: StoredKeyCheck = StoredKeyCheck.UNCHECKED,
    val entry: KeyEntry = KeyEntry.Idle,
    val replacing: Boolean = false,
    val loading: Boolean = true,
    val message: ApiKeyMessage? = null,
    val termsRequired: Boolean = false,
    val termsAccepted: Boolean = false,
) {
    val entryVisible: Boolean get() = !loading && (keySuffix == null || replacing)

    val canSave: Boolean get() = !termsRequired || termsAccepted
}

/** What is known about the stored key. */
enum class StoredKeyCheck { UNCHECKED, VERIFYING, VALID, INVALID }

/** The entry of a new key. */
sealed interface KeyEntry {
    data object Idle : KeyEntry

    data object Verifying : KeyEntry

    data class Failed(
        val reason: EntryError,
    ) : KeyEntry
}

/** Why a new key was not stored. */
enum class EntryError {
    REJECTED,
    NETWORK,
    SERVER,
    SAVE_FAILED,
    ;

    /** The key may well be valid; it can be stored without a check, e.g. to set it up offline. */
    val canSaveUnchecked: Boolean get() = this == NETWORK || this == SERVER

    companion object {
        fun of(error: AiError): EntryError =
            when (error) {
                AiError.Unauthorized, AiError.Forbidden -> REJECTED
                AiError.Offline -> NETWORK
                else -> SERVER
            }
    }
}

/** A one-off message (snackbar). */
enum class ApiKeyMessage { DELETED, CHECK_FAILED_NETWORK, CHECK_FAILED_SERVER, CHECK_NOT_ALLOWED, CLIPBOARD_CLEARED }
