package de.vikueb.dlrglernen.domain.repository

import de.vikueb.dlrglernen.domain.document.DocumentLimits
import de.vikueb.dlrglernen.domain.document.DocumentRejection
import de.vikueb.dlrglernen.domain.document.NewSourceDocument
import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.document.SourcePassage
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.flow.Flow

/**
 * The source documents of a deck ("Unterlagen"), stored as searchable passages. They stay when the deck is updated
 * and are deleted with the deck; they are never part of a deck export.
 */
interface SourceDocumentRepository {
    /** The deck's documents, oldest first. */
    fun observeDocuments(deckId: DeckId): Flow<List<SourceDocumentInfo>>

    /**
     * Stores [document] for the deck if it keeps within [limits] (checked in the same transaction), else returns why
     * not. Throws if the deck does not exist.
     */
    suspend fun add(
        deckId: DeckId,
        document: NewSourceDocument,
        limits: DocumentLimits = DocumentLimits(),
    ): DocumentRejection?

    /** Deletes one document of the deck with its passages; nothing happens if it is not there. */
    suspend fun remove(
        deckId: DeckId,
        documentId: Long,
    )

    /** All passages of the deck's documents, by document and then in document order. */
    suspend fun passages(deckId: DeckId): List<SourcePassage>
}
