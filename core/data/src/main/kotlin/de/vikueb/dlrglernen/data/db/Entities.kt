package de.vikueb.dlrglernen.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.document.SourceKind
import de.vikueb.dlrglernen.domain.model.CardContent
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.ReviewState
import java.time.Instant

@Entity(tableName = "decks")
internal data class DeckEntity(
    @PrimaryKey val id: String,
    val origin: Deck.Origin,
    val version: Int,
    val title: String,
    val description: String,
    @ColumnInfo(defaultValue = "SONSTIGES") val category: DeckCategory,
)

/**
 * A card row. Progress and chats reference the surrogate [rowId], so they survive a change of [cardId]
 * (e.g. when an update matches a card by its question).
 */
@Entity(
    tableName = "cards",
    foreignKeys = [ForeignKey(DeckEntity::class, ["id"], ["deckId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("deckId", "cardId", unique = true)],
)
internal data class CardEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val deckId: String,
    val cardId: String,
    val position: Int,
    val content: CardContent,
    val provenance: Provenance,
    val sourceReference: String?,
    val tags: List<String>,
    val contentFlags: List<ContentFlag>,
    val archived: Boolean,
)

/** Scheduling state of a reviewed card; a card without a row is new. */
@Entity(
    tableName = "review_states",
    foreignKeys = [ForeignKey(CardEntity::class, ["rowId"], ["cardRowId"], onDelete = ForeignKey.CASCADE)],
)
internal data class ReviewStateEntity(
    @PrimaryKey val cardRowId: Long,
    val phase: ReviewState.Phase,
    val stability: Double,
    val difficulty: Double,
    val due: Instant,
    val lastReview: Instant,
    val reps: Int,
    val lapses: Int,
    val step: Int,
)

/**
 * One review. The history outlives the card (its row reference becomes null) and the deck (no foreign key on
 * [deckId]), so statistics and streaks survive removals; [cardId] keeps the card id at review time.
 */
@Entity(
    tableName = "review_logs",
    foreignKeys = [ForeignKey(CardEntity::class, ["rowId"], ["cardRowId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("cardRowId"), Index("deckId", "reviewedAt"), Index("reviewedAt")],
)
internal data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deckId: String,
    val cardRowId: Long?,
    val cardId: String,
    val rating: Rating,
    val reviewedAt: Instant,
    val previousPhase: ReviewState.Phase?,
    val previousDue: Instant?,
    val elapsedDays: Long?,
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [ForeignKey(CardEntity::class, ["rowId"], ["cardRowId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("cardRowId")],
)
internal data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardRowId: Long,
    val role: ChatMessage.Role,
    val text: String,
    val createdAt: Instant,
    @ColumnInfo(defaultValue = "COMPLETE") val status: ChatMessage.Status,
    /** The passages an answer was given with (JSON); null if the document was not searched. */
    val passageRefs: List<PassageRef>? = null,
)

/** A deck's source document ("Unterlage"); deleted with the deck, untouched by deck updates. */
@Entity(
    tableName = "source_documents",
    foreignKeys = [ForeignKey(DeckEntity::class, ["id"], ["deckId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("deckId")],
)
internal data class SourceDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deckId: String,
    val name: String,
    val kind: SourceKind,
    val pageCount: Int?,
    val charCount: Int,
    val createdAt: Instant,
)

/** A searchable passage of a source document, never spanning two pages. */
@Entity(
    tableName = "source_passages",
    foreignKeys = [ForeignKey(SourceDocumentEntity::class, ["id"], ["documentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("documentId")],
)
internal data class SourcePassageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val ordinal: Int,
    val pageIndex: Int?,
    val pageLabel: String?,
    val text: String,
)
