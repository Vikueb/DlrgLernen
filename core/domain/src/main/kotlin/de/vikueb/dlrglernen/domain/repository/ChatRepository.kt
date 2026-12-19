package de.vikueb.dlrglernen.domain.repository

import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.flow.Flow
import java.time.Instant

data class ChatMessage(
    val role: Role,
    val text: String,
    val createdAt: Instant,
) {
    enum class Role { USER, ASSISTANT }
}

/** The chat about a card; it is kept while the card exists, even if the card's id or content changes. */
interface ChatRepository {
    /** Messages oldest first. */
    fun observe(
        deckId: DeckId,
        cardId: CardId,
    ): Flow<List<ChatMessage>>

    /** Appends a message stamped with the current time. */
    suspend fun append(
        deckId: DeckId,
        cardId: CardId,
        role: ChatMessage.Role,
        text: String,
    )

    suspend fun clear(
        deckId: DeckId,
        cardId: CardId,
    )
}
