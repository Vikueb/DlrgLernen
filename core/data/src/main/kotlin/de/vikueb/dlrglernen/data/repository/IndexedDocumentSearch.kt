package de.vikueb.dlrglernen.data.repository

import de.vikueb.dlrglernen.domain.document.Bm25Index
import de.vikueb.dlrglernen.domain.document.DocumentSearch
import de.vikueb.dlrglernen.domain.document.PassageQuery
import de.vikueb.dlrglernen.domain.document.SourcePassage
import de.vikueb.dlrglernen.domain.document.selectPassages
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.SourceDocumentRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [DocumentSearch] over an in-memory [Bm25Index] of one deck's passages, built on [dispatcher] at the first search and
 * kept until [release] or until the deck or its documents change (one deck is open at a time, so one index is enough).
 */
@Singleton
internal class IndexedDocumentSearch(
    private val documents: SourceDocumentRepository,
    private val dispatcher: CoroutineDispatcher,
) : DocumentSearch {
    @Inject
    constructor(documents: SourceDocumentRepository) : this(documents, Dispatchers.Default)

    private val mutex = Mutex()

    @Volatile
    private var cached: Pair<Key, Bm25Index>? = null

    override suspend fun search(
        deckId: DeckId,
        query: PassageQuery,
    ): List<SourcePassage> {
        val index = index(deckId) ?: return emptyList()
        return withContext(dispatcher) { selectPassages(index, query) }
    }

    override fun release() {
        cached = null
    }

    private suspend fun index(deckId: DeckId): Bm25Index? =
        mutex.withLock {
            val ids = documents.observeDocuments(deckId).first().map { it.id }
            if (ids.isEmpty()) return null
            val key = Key(deckId, ids)
            cached?.takeIf { it.first == key }?.second
                ?: withContext(dispatcher) { Bm25Index(documents.passages(deckId)) }.also { cached = key to it }
        }

    private data class Key(
        val deckId: DeckId,
        val documentIds: List<Long>,
    )
}
