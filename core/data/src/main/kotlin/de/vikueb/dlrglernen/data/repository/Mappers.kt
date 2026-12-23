package de.vikueb.dlrglernen.data.repository

import de.vikueb.dlrglernen.data.db.CardEntity
import de.vikueb.dlrglernen.data.db.ChatMessageEntity
import de.vikueb.dlrglernen.data.db.DeckEntity
import de.vikueb.dlrglernen.data.db.DeckSummaryRow
import de.vikueb.dlrglernen.data.db.ReviewLogEntity
import de.vikueb.dlrglernen.data.db.ReviewStateEntity
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState

/** Row id of a card that is not stored yet; Room assigns one on insert. */
internal const val NEW_ROW = 0L

internal fun Deck.toEntity() = DeckEntity(id.value, origin, version, title, description, category, passPercent)

internal fun DeckEntity.toDomain(cards: List<Card>) = Deck(DeckId(id), title, description, version, origin, cards, category, passPercent)

internal fun DeckSummaryRow.toDomain() = DeckSummary(DeckId(id), title, description, origin, version, cardCount, category, passPercent)

internal fun Card.toEntity(
    deckId: DeckId,
    position: Int,
    rowId: Long = NEW_ROW,
) = CardEntity(rowId, deckId.value, id.value, position, content, provenance, sourceReference, tags, contentFlags, archived)

internal fun CardEntity.toDomain() = Card(CardId(cardId), content, provenance, sourceReference, tags, contentFlags, archived)

internal fun ReviewState.toEntity(cardRowId: Long) =
    ReviewStateEntity(cardRowId, phase, stability, difficulty, due, lastReview, reps, lapses, step)

internal fun ReviewStateEntity.toDomain() = ReviewState(phase, stability, difficulty, due, lastReview, reps, lapses, step)

internal fun ReviewLog.toEntity(
    deckId: DeckId,
    cardId: CardId,
    cardRowId: Long,
) = ReviewLogEntity(
    deckId = deckId.value,
    cardRowId = cardRowId,
    cardId = cardId.value,
    rating = rating,
    reviewedAt = reviewedAt,
    previousPhase = previousPhase,
    previousDue = previousDue,
    elapsedDays = elapsedDays,
)

internal fun ReviewLogEntity.toDomain() = ReviewLog(rating, reviewedAt, previousPhase, previousDue, elapsedDays)

internal fun ChatMessageEntity.toDomain() = ChatMessage(role, text, createdAt, status, passageRefs)
