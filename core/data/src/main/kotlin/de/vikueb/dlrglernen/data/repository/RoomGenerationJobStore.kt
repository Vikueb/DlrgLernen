package de.vikueb.dlrglernen.data.repository

import de.vikueb.dlrglernen.data.db.DatabaseAccess
import de.vikueb.dlrglernen.data.db.GenerationJobCardEntity
import de.vikueb.dlrglernen.data.db.GenerationJobEntity
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.generation.GenerationJob
import de.vikueb.dlrglernen.domain.generation.GenerationJobStore
import de.vikueb.dlrglernen.domain.generation.JobDocument
import de.vikueb.dlrglernen.domain.generation.JobProgress
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock

/**
 * [GenerationJobStore] in the encrypted database (job and cards) and an [EncryptedJobDocument] (the document).
 * Writing the document comes first: a job row without its document counts as none.
 */
internal class RoomGenerationJobStore(
    private val db: DatabaseAccess,
    private val documentFile: EncryptedJobDocument,
    private val clock: Clock,
    private val io: CoroutineDispatcher,
) : GenerationJobStore {
    override fun observe(): Flow<JobSummary?> =
        db
            .observe {
                combine(generationJobDao().observeJob(), generationJobDao().observeCardCount()) { job, cards ->
                    job?.takeUnless { it.expired() }?.let { JobSummary(it.existingTitle ?: it.title, it.nextChunk, it.chunkCount, cards) }
                }
            }.distinctUntilChanged()

    override suspend fun job(): GenerationJob? {
        val (job, cards) = db.read { generationJobDao().let { it.job() to it.cards() } }
        if (job == null) {
            // A document without a job (a crash between the two) is never needed again.
            withContext(io) { documentFile.delete() }
            return null
        }
        if (job.expired() || !withContext(io) { documentFile.exists() }) {
            discard()
            return null
        }
        return job.toDomain(cards.map { it.toDomain() })
    }

    override suspend fun <T : Any> document(read: (InputStream) -> T): T? {
        if (db.read { generationJobDao().job() } == null) return null
        return withContext(io) { documentFile.read(read) } ?: run {
            discard()
            null
        }
    }

    override suspend fun start(
        job: GenerationJob,
        write: (OutputStream) -> Unit,
    ) {
        discard()
        withContext(io) { documentFile.write(write) }
        db.transaction {
            generationJobDao().upsert(job.toEntity())
            generationJobDao().insertCards(job.progress.cards.toEntities(from = 0))
        }
    }

    override suspend fun record(progress: JobProgress) {
        db.transaction {
            val dao = generationJobDao()
            val job = dao.job() ?: return@transaction
            val stored = dao.cardCount()
            dao.insertCards(progress.cards.drop(stored).toEntities(from = stored))
            dao.upsert(job.withProgress(progress))
        }
    }

    override suspend fun discard() {
        db.transaction {
            generationJobDao().deleteCards()
            generationJobDao().deleteJob()
        }
        withContext(io) { documentFile.delete() }
    }

    private fun GenerationJobEntity.expired() = clock.instant() >= createdAt + GenerationJob.MAX_AGE

    private fun GenerationJob.toEntity() =
        GenerationJobEntity(
            deckId = deckId.value,
            title = title,
            category = category,
            existingDeckId = existing?.value,
            existingTitle = existingTitle,
            provider = selection.provider,
            model = selection.model,
            cardMix = cardMix,
            documentName = document.name,
            pageCount = document.pages,
            charCount = document.chars,
            chunkCount = chunks,
            nextChunk = 0,
            rejected = 0,
            duplicates = 0,
            skippedPages = "",
            skippedSections = 0,
            incomplete = "",
            createdAt = createdAt,
        ).withProgress(progress)

    private fun GenerationJobEntity.withProgress(progress: JobProgress) =
        copy(
            nextChunk = progress.nextChunk,
            rejected = progress.rejected,
            duplicates = progress.duplicates,
            skippedPages = progress.skipped.joinToString(",") { "${it.first}-${it.last}" },
            skippedSections = progress.skippedSections,
            incomplete = progress.incomplete.joinToString(","),
        )

    private fun GenerationJobEntity.toDomain(cards: List<Card>) =
        GenerationJob(
            DeckId(deckId),
            title,
            category,
            existingDeckId?.let(::DeckId),
            existingTitle,
            AiSelection(provider, model),
            cardMix,
            JobDocument(documentName, pageCount, charCount),
            chunkCount,
            JobProgress(
                nextChunk,
                cards,
                rejected,
                duplicates,
                skippedPages.split(',').filter(String::isNotEmpty).map { range ->
                    range.split('-').let { (first, last) -> first.toInt()..last.toInt() }
                },
                skippedSections,
                incomplete.split(',').filter(String::isNotEmpty).map(String::toInt),
            ),
            createdAt,
        )

    private fun List<Card>.toEntities(from: Int) =
        mapIndexed { index, card ->
            GenerationJobCardEntity(
                position = from + index,
                cardId = card.id.value,
                content = card.content,
                provenance = card.provenance,
                sourceReference = card.sourceReference,
                tags = card.tags,
                contentFlags = card.contentFlags,
            )
        }

    private fun GenerationJobCardEntity.toDomain() = Card(CardId(cardId), content, provenance, sourceReference, tags, contentFlags)
}
