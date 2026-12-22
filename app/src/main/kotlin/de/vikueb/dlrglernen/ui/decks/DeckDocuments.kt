package de.vikueb.dlrglernen.ui.decks

import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.SourceDocumentRepository
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.ui.generate.problem
import de.vikueb.dlrglernen.ui.importing.SourceAttacher
import de.vikueb.dlrglernen.ui.importing.SourceDocument
import de.vikueb.dlrglernen.ui.importing.SourceReadResult
import de.vikueb.dlrglernen.ui.importing.SourceReader
import kotlinx.coroutines.flow.Flow
import timber.log.Timber
import javax.inject.Inject

/**
 * The documents ("Unterlagen") of a deck, added and removed from its menu without creating cards. The user's own copy
 * of a handbook can so also join a bundled deck; nothing of it leaves the device until the chat sends passages.
 */
class DeckDocuments
    @Inject
    constructor(
        private val reader: SourceReader,
        private val attacher: SourceAttacher,
        private val documents: SourceDocumentRepository,
    ) {
        fun observe(deckId: DeckId): Flow<List<SourceDocumentInfo>> = documents.observeDocuments(deckId)

        /** Reads the picked [uri] and keeps it for [deckId]; a PDF's private copy is deleted afterwards. */
        suspend fun add(
            deckId: DeckId,
            uri: String,
        ): DeckMessage =
            when (val read = reader.read(uri)) {
                is SourceReadResult.Read -> {
                    try {
                        DeckMessage.DocumentAdded(attacher.attach(deckId, read.document))
                    } finally {
                        (read.document as? SourceDocument.Pdf)?.file?.delete()
                    }
                }

                else -> {
                    DeckMessage.DocumentUnusable(read.problem())
                }
            }

        suspend fun remove(
            deckId: DeckId,
            documentId: Long,
        ): DeckMessage =
            suspendRunCatching { documents.remove(deckId, documentId) }.fold(
                onSuccess = { DeckMessage.DocumentRemoved() },
                onFailure = {
                    Timber.e(it, "Cannot remove the document")
                    DeckMessage.DocumentRemoveFailed()
                },
            )
    }
