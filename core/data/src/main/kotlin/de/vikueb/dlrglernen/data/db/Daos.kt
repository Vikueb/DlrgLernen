package de.vikueb.dlrglernen.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import de.vikueb.dlrglernen.domain.model.Deck
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Finds the surrogate row id of a card by its deck and card id. */
internal interface CardRowLookup {
    @Query("SELECT rowId FROM cards WHERE deckId = :deckId AND cardId = :cardId")
    suspend fun cardRowId(
        deckId: String,
        cardId: String,
    ): Long?
}

internal data class CardRowId(
    val rowId: Long,
    val cardId: String,
)

internal data class DeckSummaryRow(
    val id: String,
    val title: String,
    val description: String,
    val origin: Deck.Origin,
    val version: Int,
    val cardCount: Int,
    val newCount: Int,
    val dueCount: Int,
)

@Dao
internal interface DeckDao {
    @Query(
        """
        SELECT d.id, d.title, d.description, d.origin, d.version,
            COUNT(c.rowId) AS cardCount,
            COUNT(c.rowId) - COUNT(s.cardRowId) AS newCount,
            COUNT(CASE WHEN s.due <= :now THEN 1 END) AS dueCount
        FROM decks d
        LEFT JOIN cards c ON c.deckId = d.id AND c.archived = 0
        LEFT JOIN review_states s ON s.cardRowId = c.rowId
        GROUP BY d.id
        ORDER BY d.title COLLATE NOCASE, d.id
        """,
    )
    fun observeSummaries(now: Instant): Flow<List<DeckSummaryRow>>

    @Query("SELECT * FROM decks WHERE id = :id")
    suspend fun deck(id: String): DeckEntity?

    @Query("SELECT * FROM cards WHERE deckId = :deckId ORDER BY position")
    suspend fun cards(deckId: String): List<CardEntity>

    @Query("SELECT rowId, cardId FROM cards WHERE deckId = :deckId")
    suspend fun cardRowIds(deckId: String): List<CardRowId>

    @Insert
    suspend fun insert(deck: DeckEntity)

    /** Returns the number of updated rows (0 if the deck does not exist). */
    @Update
    suspend fun update(deck: DeckEntity): Int

    @Insert
    suspend fun insertCards(cards: List<CardEntity>)

    @Update
    suspend fun updateCards(cards: List<CardEntity>)

    @Delete(entity = CardEntity::class)
    suspend fun deleteCards(cards: List<CardRowId>)

    @Query("DELETE FROM decks WHERE id = :id")
    suspend fun delete(id: String)
}

internal data class CardWithState(
    @Embedded val card: CardEntity,
    @Relation(parentColumn = "rowId", entityColumn = "cardRowId")
    val state: ReviewStateEntity?,
)

internal data class StudiedCounts(
    val newCards: Int,
    val reviews: Int,
)

@Dao
internal interface ReviewDao : CardRowLookup {
    @Transaction
    @Query("SELECT * FROM cards WHERE deckId = :deckId AND archived = 0 ORDER BY position")
    suspend fun activeCardsWithState(deckId: String): List<CardWithState>

    @Upsert
    suspend fun upsert(state: ReviewStateEntity)

    @Insert
    suspend fun insert(log: ReviewLogEntity)

    /** Phase names are pinned by StoredNamesTest. */
    @Query(
        """
        SELECT COUNT(CASE WHEN previousPhase IS NULL THEN 1 END) AS newCards,
            COUNT(CASE WHEN previousPhase = 'REVIEW' THEN 1 END) AS reviews
        FROM review_logs WHERE deckId = :deckId AND reviewedAt >= :since
        """,
    )
    suspend fun studiedSince(
        deckId: String,
        since: Instant,
    ): StudiedCounts

    @Query("SELECT * FROM review_logs WHERE reviewedAt >= :since ORDER BY reviewedAt, id")
    suspend fun logsSince(since: Instant): List<ReviewLogEntity>
}

@Dao
internal interface ChatDao : CardRowLookup {
    @Query(
        """
        SELECT m.* FROM chat_messages m JOIN cards c ON c.rowId = m.cardRowId
        WHERE c.deckId = :deckId AND c.cardId = :cardId
        ORDER BY m.createdAt, m.id
        """,
    )
    fun observe(
        deckId: String,
        cardId: String,
    ): Flow<List<ChatMessageEntity>>

    @Insert
    suspend fun insert(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE cardRowId = :cardRowId")
    suspend fun clear(cardRowId: Long)
}
