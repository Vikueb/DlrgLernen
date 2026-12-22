package de.vikueb.dlrglernen.data.repository

import de.vikueb.dlrglernen.data.db.DatabaseAccess
import de.vikueb.dlrglernen.data.db.SourceDocumentEntity
import de.vikueb.dlrglernen.data.db.SourcePassageEntity
import de.vikueb.dlrglernen.domain.document.DocumentLimits
import de.vikueb.dlrglernen.domain.document.DocumentRejection
import de.vikueb.dlrglernen.domain.document.NewSourceDocument
import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.document.SourcePassage
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.SourceDocumentRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject

internal class RoomSourceDocumentRepository
    @Inject
    constructor(
        private val db: DatabaseAccess,
        private val clock: Clock,
    ) : SourceDocumentRepository {
        override fun observeDocuments(deckId: DeckId): Flow<List<SourceDocumentInfo>> =
            db
                .observe { sourceDocumentDao().observeDocuments(deckId.value) }
                .map { rows -> rows.map { it.toDomain() } }
                .distinctUntilChanged()

        override suspend fun add(
            deckId: DeckId,
            document: NewSourceDocument,
            limits: DocumentLimits,
        ): DocumentRejection? =
            db.transaction {
                val dao = sourceDocumentDao()
                checkNotNull(deckDao().deck(deckId.value)) { "the deck of the document is not stored" }
                val (same, others) = dao.documents(deckId.value).map { it.toDomain() }.partition(document::sameAs)
                limits.rejection(others, document)?.let { return@transaction it }
                same.forEach { dao.delete(deckId.value, it.id) }
                val id =
                    dao.insert(
                        SourceDocumentEntity(
                            deckId = deckId.value,
                            name = document.name,
                            kind = document.kind,
                            pageCount = document.pageCount,
                            charCount = document.charCount,
                            createdAt = clock.instant(),
                        ),
                    )
                dao.insertPassages(document.passages.map { SourcePassageEntity(0, id, it.ordinal, it.pageIndex, it.pageLabel, it.text) })
                null
            }

        override suspend fun remove(
            deckId: DeckId,
            documentId: Long,
        ) {
            db.transaction { sourceDocumentDao().delete(deckId.value, documentId) }
        }

        override suspend fun passages(deckId: DeckId): List<SourcePassage> =
            db.read {
                sourceDocumentDao().passages(deckId.value).map {
                    SourcePassage(it.id, it.documentId, it.documentName, it.ordinal, it.pageIndex, it.pageLabel, it.text)
                }
            }

        private fun SourceDocumentEntity.toDomain() = SourceDocumentInfo(id, name, kind, pageCount, charCount, createdAt)
    }
