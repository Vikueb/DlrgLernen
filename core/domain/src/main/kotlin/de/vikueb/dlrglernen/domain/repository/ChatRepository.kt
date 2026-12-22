package de.vikueb.dlrglernen.domain.repository

import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.flow.Flow

/**
 * The chat about a card; it is kept while the card exists, even if the card's id or content changes, and deleted
 * with the card.
 */
interface ChatRepository {
    /** Messages oldest first. */
    fun observe(
        deckId: DeckId,
        cardId: CardId,
    ): Flow<List<ChatMessage>>

    /** The number of messages in the chat about one card, counted by the store (no messages are loaded). */
    fun observeMessageCount(
        deckId: DeckId,
        cardId: CardId,
    ): Flow<Int>

    /** The cards of [deckId] that have a chat. */
    fun observeCardsWithChat(deckId: DeckId): Flow<Set<CardId>>

    /** The number of cards (of all decks) that have a chat. */
    fun observeChatCount(): Flow<Int>

    /**
     * Stores a question and the answer to it, both stamped with the current time. Only exchanges with an answer are
     * stored; both must contain visible text. Keeps at most [ChatLimits.MAX_STORED_MESSAGES] messages per card,
     * removing the oldest. An answer longer than [ChatLimits.MAX_ANSWER_CHARS] is cut and stored as truncated.
     * [passages] are stored with the answer (see [ChatMessage.passages]).
     */
    suspend fun appendExchange(
        deckId: DeckId,
        cardId: CardId,
        question: String,
        answer: String,
        answerStatus: ChatMessage.Status,
        passages: List<PassageRef>? = null,
    )

    /**
     * Removes the last exchange (the question and its answer, with its passages) in one transaction, if the chat ends
     * with [question] and an answer to it; false (nothing removed) otherwise. For editing the last question.
     */
    suspend fun removeLastExchange(
        deckId: DeckId,
        cardId: CardId,
        question: String,
    ): Boolean

    suspend fun clear(
        deckId: DeckId,
        cardId: CardId,
    )

    /** Deletes the chats of all cards. */
    suspend fun clearAll()
}
