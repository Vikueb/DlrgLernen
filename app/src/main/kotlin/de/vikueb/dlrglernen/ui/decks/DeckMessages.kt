package de.vikueb.dlrglernen.ui.decks

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** A confirmation shown once as a snackbar on the deck list. */
sealed interface DeckMessage {
    data class Imported(
        val title: String,
    ) : DeckMessage

    data class Updated(
        val title: String,
    ) : DeckMessage

    data object Deleted : DeckMessage
}

/** Carries a [DeckMessage] from the screen that saved (e.g. the import) to the deck list, which shows it. */
@Singleton
class DeckMessages
    @Inject
    constructor() {
        private val current = MutableStateFlow<DeckMessage?>(null)
        val message: StateFlow<DeckMessage?> = current.asStateFlow()

        fun post(message: DeckMessage) {
            current.value = message
        }

        /** Removes [message] once it was shown; a newer message stays. */
        fun shown(message: DeckMessage) = current.update { if (it === message) null else it }
    }
