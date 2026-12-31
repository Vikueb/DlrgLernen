package de.vikueb.dlrglernen.domain.session

import de.vikueb.dlrglernen.domain.fsrs.ReviewResult
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** [ReviewRepository] serving fixed schedules and studied counts; records the `since` it was asked for. */
class FakeReviewRepository : ReviewRepository {
    val schedules = MutableStateFlow<Map<DeckId, List<ReviewState?>>>(emptyMap())
    val studied = mutableMapOf<DeckId, DailyCounts>()
    val studiedSinceCalls = mutableListOf<Instant>()

    override fun observeSchedules(): Flow<Map<DeckId, List<ReviewState?>>> = schedules

    override suspend fun studiedSince(
        deckId: DeckId,
        since: Instant,
    ): DailyCounts {
        studiedSinceCalls += since
        return studied[deckId] ?: DailyCounts()
    }

    override suspend fun studyItems(deckId: DeckId): List<StudyItem> = error("not used")

    override suspend fun saveReview(
        deckId: DeckId,
        cardId: CardId,
        result: ReviewResult,
    ) = error("not used")

    override suspend fun undoLastReview(
        deckId: DeckId,
        cardId: CardId,
        previous: ReviewState?,
    ) = error("not used")

    override suspend fun reviewLogs(since: Instant): List<ReviewLog> = error("not used")

    override suspend fun reviewDays(zone: ZoneId): Set<LocalDate> = error("not used")
}
