package de.vikueb.dlrglernen.ui.decks

import de.vikueb.dlrglernen.ui.generate.SourceProblem
import de.vikueb.dlrglernen.ui.importing.AttachResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A confirmation or failure shown once as a snackbar on the deck list. Deliberately no data classes: each message is
 * an event of its own, so two equal ones in a row (two deletions) both show.
 */
sealed interface DeckMessage {
    class Imported(
        val title: String,
    ) : DeckMessage

    class Updated(
        val title: String,
    ) : DeckMessage

    class Deleted : DeckMessage

    /** [count] cards created from a document were saved; [document] says whether the document was kept for the chat. */
    class Generated(
        val count: Int,
        val document: AttachResult? = null,
    ) : DeckMessage

    class DocumentAdded(
        val result: AttachResult,
    ) : DeckMessage

    class DocumentUnusable(
        val problem: SourceProblem,
    ) : DeckMessage

    class DocumentRemoved : DeckMessage

    class DocumentRemoveFailed : DeckMessage

    class ChangeFailed : DeckMessage

    class DeleteFailed : DeckMessage

    class Exported : DeckMessage

    class ExportTooLarge : DeckMessage

    class ExportFailed : DeckMessage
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
