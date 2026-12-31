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
import de.vikueb.dlrglernen.domain.model.DeckCategory
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** 15 minutes: the granularity of every zone offset, used to find local review days in SQL. */
internal const val QUARTER_HOUR_MILLIS = 900_000L

/** Finds the surrogate row id of a card by its deck and card id. */
internal interface CardRowLookup {
    @Query("SELECT rowId FROM cards WHERE deckId = :deckId AND cardId = :cardId")
    suspend fun cardRowId(
        deckId: String,
        cardId: String,
    ): Long?
}

internal data class CardRow(
    val rowId: Long,
    val cardId: String,
    val position: Int,
)

internal data class DeckSummaryRow(
    val id: String,
    val title: String,
    val description: String,
    val origin: Deck.Origin,
    val version: Int,
    val cardCount: Int,
    val category: DeckCategory,
    val passPercent: Int?,
)

@Dao
internal interface DeckDao {
    /** Unordered: titles are sorted with a German collator in Kotlin. */
    @Query(
        """
        SELECT d.id, d.title, d.description, d.origin, d.version, COUNT(c.rowId) AS cardCount, d.category, d.passPercent
        FROM decks d LEFT JOIN cards c ON c.deckId = d.id AND c.archived = 0
        GROUP BY d.id
        """,
    )
    fun observeSummaries(): Flow<List<DeckSummaryRow>>

    @Query("SELECT * FROM decks WHERE id = :id")
    suspend fun deck(id: String): DeckEntity?

    @Query("SELECT * FROM cards WHERE deckId = :deckId ORDER BY position")
    suspend fun cards(deckId: String): List<CardEntity>

    @Query("SELECT rowId, cardId, position FROM cards WHERE deckId = :deckId")
    suspend fun cardRows(deckId: String): List<CardRow>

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
    suspend fun deleteCards(cards: List<CardRow>)

    /** These return the number of changed rows: 0 unless a user deck has this id. */
    @Query("UPDATE decks SET title = :title WHERE id = :id AND origin = 'USER'")
    suspend fun renameUserDeck(
        id: String,
        title: String,
    ): Int

    @Query("UPDATE decks SET category = :category WHERE id = :id AND origin = 'USER'")
    suspend fun changeUserDeckCategory(
        id: String,
        category: DeckCategory,
    ): Int

    /** Any deck, also a bundled one (F.20: it can be added again from the catalog). */
    @Query("DELETE FROM decks WHERE id = :id")
    suspend fun deleteDeck(id: String): Int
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

internal data class ScheduleRow(
    val deckId: String,
    @Embedded val state: ReviewStateEntity?,
)

@Dao
internal interface ReviewDao : CardRowLookup {
    @Query(
        """
        SELECT c.deckId, s.* FROM cards c LEFT JOIN review_states s ON s.cardRowId = c.rowId
        WHERE c.archived = 0 ORDER BY c.deckId, c.position
        """,
    )
    fun observeSchedules(): Flow<List<ScheduleRow>>

    @Transaction
    @Query("SELECT * FROM cards WHERE deckId = :deckId AND archived = 0 ORDER BY position")
    suspend fun activeCardsWithState(deckId: String): List<CardWithState>

    @Upsert
    suspend fun upsert(state: ReviewStateEntity)

    @Insert
    suspend fun insert(log: ReviewLogEntity)

    @Query("DELETE FROM review_states WHERE cardRowId = :cardRowId")
    suspend fun deleteState(cardRowId: Long)

    @Query("DELETE FROM review_logs WHERE id = (SELECT MAX(id) FROM review_logs WHERE cardRowId = :cardRowId)")
    suspend fun deleteLatestLog(cardRowId: Long)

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

    /**
     * The distinct quarter hours (epoch millis / [QUARTER_HOUR_MILLIS]) with reviews: at most 96 rows per day. Every
     * zone offset is a multiple of 15 minutes, so a quarter hour never spans two local days.
     */
    @Query("SELECT DISTINCT reviewedAt / $QUARTER_HOUR_MILLIS FROM review_logs")
    suspend fun reviewQuarterHours(): List<Long>
}

@Dao
internal interface ChatDao : CardRowLookup {
    @Query(
        """
        SELECT m.* FROM chat_messages m JOIN cards c ON c.rowId = m.cardRowId
        WHERE c.deckId = :deckId AND c.cardId = :cardId
        ORDER BY m.id
        """,
    )
    fun observe(
        deckId: String,
        cardId: String,
    ): Flow<List<ChatMessageEntity>>

    @Query("SELECT COUNT(*) FROM chat_messages m JOIN cards c ON c.rowId = m.cardRowId WHERE c.deckId = :deckId AND c.cardId = :cardId")
    fun observeMessageCount(
        deckId: String,
        cardId: String,
    ): Flow<Int>

    @Query("SELECT DISTINCT c.cardId FROM chat_messages m JOIN cards c ON c.rowId = m.cardRowId WHERE c.deckId = :deckId")
    fun observeCardsWithChat(deckId: String): Flow<List<String>>

    @Query("SELECT COUNT(DISTINCT cardRowId) FROM chat_messages")
    fun observeChatCount(): Flow<Int>

    @Insert
    suspend fun insert(messages: List<ChatMessageEntity>)

    /** Deletes all but the newest [keep] messages of the card. */
    @Query(
        """
        DELETE FROM chat_messages WHERE cardRowId = :cardRowId AND id NOT IN
            (SELECT id FROM chat_messages WHERE cardRowId = :cardRowId ORDER BY id DESC LIMIT :keep)
        """,
    )
    suspend fun prune(
        cardRowId: Long,
        keep: Int,
    )

    /** The newest [count] messages of the card, newest first. */
    @Query("SELECT * FROM chat_messages WHERE cardRowId = :cardRowId ORDER BY id DESC LIMIT :count")
    suspend fun newest(
        cardRowId: Long,
        count: Int,
    ): List<ChatMessageEntity>

    @Query("DELETE FROM chat_messages WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("DELETE FROM chat_messages WHERE cardRowId = :cardRowId")
    suspend fun clear(cardRowId: Long)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

/** A passage with the name of its document, for search and prompts. */
internal data class PassageRow(
    val id: Long,
    val documentId: Long,
    val documentName: String,
    val ordinal: Int,
    val pageIndex: Int?,
    val pageLabel: String?,
    val text: String,
)

@Dao
internal interface SourceDocumentDao {
    @Query("SELECT * FROM source_documents WHERE deckId = :deckId ORDER BY id")
    fun observeDocuments(deckId: String): Flow<List<SourceDocumentEntity>>

    @Query("SELECT * FROM source_documents WHERE deckId = :deckId ORDER BY id")
    suspend fun documents(deckId: String): List<SourceDocumentEntity>

    @Insert
    suspend fun insert(document: SourceDocumentEntity): Long

    @Insert
    suspend fun insertPassages(passages: List<SourcePassageEntity>)

    @Query("DELETE FROM source_documents WHERE deckId = :deckId AND id = :id")
    suspend fun delete(
        deckId: String,
        id: Long,
    )

    @Query(
        """
        SELECT p.id, p.documentId, d.name AS documentName, p.ordinal, p.pageIndex, p.pageLabel, p.text
        FROM source_passages p JOIN source_documents d ON d.id = p.documentId
        WHERE d.deckId = :deckId
        ORDER BY d.id, p.ordinal
        """,
    )
    suspend fun passages(deckId: String): List<PassageRow>
}

/** The one resumable card generation; deleting the job deletes its cards. */
@Dao
internal interface GenerationJobDao {
    @Query("SELECT * FROM generation_jobs WHERE id = ${GenerationJobEntity.SINGLE}")
    suspend fun job(): GenerationJobEntity?

    @Query("SELECT * FROM generation_jobs WHERE id = ${GenerationJobEntity.SINGLE}")
    fun observeJob(): Flow<GenerationJobEntity?>

    @Query("SELECT COUNT(*) FROM generation_job_cards")
    fun observeCardCount(): Flow<Int>

    @Query("SELECT * FROM generation_job_cards ORDER BY position")
    suspend fun cards(): List<GenerationJobCardEntity>

    @Query("SELECT COUNT(*) FROM generation_job_cards")
    suspend fun cardCount(): Int

    @Upsert
    suspend fun upsert(job: GenerationJobEntity)

    @Insert
    suspend fun insertCards(cards: List<GenerationJobCardEntity>)

    @Query("DELETE FROM generation_job_cards")
    suspend fun deleteCards()

    @Query("DELETE FROM generation_jobs")
    suspend fun deleteJob()
}

@Dao
internal interface ExamSettingsDao {
    @Query("SELECT * FROM exam_settings WHERE deckId = :deckId")
    suspend fun get(deckId: String): ExamSettingsEntity?

    @Upsert
    suspend fun upsert(settings: ExamSettingsEntity)
}
