package de.vikueb.dlrglernen.security

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Secrets that were lost and recreated, together with the data they protected. */
enum class KeyLoss {
    /** The keyset (and with it the stored API key) after the Keystore key was lost. */
    KEYSET,

    /** The database passphrase, so the database with all progress was reset. */
    DATABASE,
}

/** Records every reset of lost secrets until the user has been told (no silent wipe). */
interface KeyLossSignal {
    val losses: StateFlow<Set<KeyLoss>>

    fun report(loss: KeyLoss)

    /** The user has seen the losses. */
    fun acknowledge()
}

/** [KeyLossSignal] persisted in [prefs], so a loss is still shown after a restart. */
class PreferencesKeyLossSignal(
    private val prefs: SharedPreferences,
) : KeyLossSignal {
    private val state = MutableStateFlow(KeyLoss.entries.filter { prefs.getBoolean(it.name, false) }.toSet())
    override val losses: StateFlow<Set<KeyLoss>> = state.asStateFlow()

    override fun report(loss: KeyLoss) {
        prefs.commitOrThrow { putBoolean(loss.name, true) }
        state.update { it + loss }
    }

    override fun acknowledge() {
        prefs.commitOrThrow { clear() }
        state.value = emptySet()
    }
}
