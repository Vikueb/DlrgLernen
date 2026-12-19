package de.vikueb.dlrglernen.data.repository

import androidx.room.withTransaction
import de.vikueb.dlrglernen.data.db.DlrgDatabase
import de.vikueb.dlrglernen.domain.fsrs.ReviewResult
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.session.StudyItem
import javax.inject.Inject

internal class RoomReviewRepository
    @Inject
    constructor(
        private val db: DlrgDatabase,
    ) : ReviewRepository {
        private val dao = db.reviewDao()

        override suspend fun studyItems(deckId: DeckId): List<StudyItem> =
            dao.activeCardsWithState(deckId.value).map { StudyItem(it.card.toDomain(), it.state?.toDomain()) }

        override suspend fun saveReview(
            deckId: DeckId,
            cardId: CardId,
            result: ReviewResult,
        ) = db.withTransaction {
            val rowId = checkNotNull(dao.cardRowId(deckId.value, cardId.value)) { "the reviewed card is not stored" }
            dao.upsert(result.state.toEntity(rowId))
            dao.insert(result.log.toEntity(rowId))
        }
    }
