package de.vikueb.dlrglernen.data.repository

import de.vikueb.dlrglernen.data.db.DatabaseAccess
import de.vikueb.dlrglernen.data.db.QUARTER_HOUR_MILLIS
import de.vikueb.dlrglernen.data.db.ReviewDao
import de.vikueb.dlrglernen.domain.fsrs.ReviewResult
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.session.DailyCounts
import de.vikueb.dlrglernen.domain.session.StudyItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

internal class RoomReviewRepository
    @Inject
    constructor(
        private val db: DatabaseAccess,
    ) : ReviewRepository {
        override suspend fun studyItems(deckId: DeckId): List<StudyItem> =
            db.read { reviewDao().activeCardsWithState(deckId.value) }.map { StudyItem(it.card.toDomain(), it.state?.toDomain()) }

        override fun observeSchedules(): Flow<Map<DeckId, List<ReviewState?>>> =
            db.observe { reviewDao().observeSchedules() }.map { rows ->
                rows.groupBy({ DeckId(it.deckId) }, { it.state?.toDomain() })
            }

        override suspend fun saveReview(
            deckId: DeckId,
            cardId: CardId,
            result: ReviewResult,
        ) = db.transaction {
            val dao = reviewDao()
            val rowId = dao.reviewedRowId(deckId, cardId)
            dao.upsert(result.state.toEntity(rowId))
            dao.insert(result.log.toEntity(deckId, cardId, rowId))
        }

        override suspend fun undoLastReview(
            deckId: DeckId,
            cardId: CardId,
            previous: ReviewState?,
        ) = db.transaction {
            val dao = reviewDao()
            val rowId = dao.reviewedRowId(deckId, cardId)
            dao.deleteLatestLog(rowId)
            if (previous == null) dao.deleteState(rowId) else dao.upsert(previous.toEntity(rowId))
        }

        private suspend fun ReviewDao.reviewedRowId(
            deckId: DeckId,
            cardId: CardId,
        ) = checkNotNull(cardRowId(deckId.value, cardId.value)) { "the reviewed card is not stored" }

        override suspend fun studiedSince(
            deckId: DeckId,
            since: Instant,
        ): DailyCounts = db.read { reviewDao().studiedSince(deckId.value, since) }.let { DailyCounts(it.newCards, it.reviews) }

        override suspend fun reviewLogs(since: Instant): List<ReviewLog> = db.read { reviewDao().logsSince(since) }.map { it.toDomain() }

        override suspend fun reviewDays(zone: ZoneId): Set<LocalDate> =
            db.read { reviewDao().reviewQuarterHours() }.mapTo(HashSet()) {
                Instant.ofEpochMilli(it * QUARTER_HOUR_MILLIS).atZone(zone).toLocalDate()
            }
    }
