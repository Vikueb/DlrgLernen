package de.vikueb.dlrglernen.data.repository

import de.vikueb.dlrglernen.data.db.ChatMessageEntity
import de.vikueb.dlrglernen.data.db.DatabaseAccess
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject

internal class RoomChatRepository
    @Inject
    constructor(
        private val db: DatabaseAccess,
        private val clock: Clock,
    ) : ChatRepository {
        override fun observe(
            deckId: DeckId,
            cardId: CardId,
        ): Flow<List<ChatMessage>> = db.observe { chatDao().observe(deckId.value, cardId.value) }.map { rows -> rows.map { it.toDomain() } }

        override suspend fun append(
            deckId: DeckId,
            cardId: CardId,
            role: ChatMessage.Role,
            text: String,
        ) {
            db.transaction {
                val rowId = checkNotNull(chatDao().cardRowId(deckId.value, cardId.value)) { "the card of the chat is not stored" }
                chatDao().insert(ChatMessageEntity(cardRowId = rowId, role = role, text = text, createdAt = clock.instant()))
            }
        }

        override suspend fun clear(
            deckId: DeckId,
            cardId: CardId,
        ) {
            db.transaction { chatDao().cardRowId(deckId.value, cardId.value)?.let { chatDao().clear(it) } }
        }
    }
