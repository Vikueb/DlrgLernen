package de.vikueb.dlrglernen.data.repository

import de.vikueb.dlrglernen.data.db.ChatMessageEntity
import de.vikueb.dlrglernen.data.db.DlrgDatabase
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.ChatMessage
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject

internal class RoomChatRepository
    @Inject
    constructor(
        db: DlrgDatabase,
        private val clock: Clock,
    ) : ChatRepository {
        private val dao = db.chatDao()

        override fun observe(
            deckId: DeckId,
            cardId: CardId,
        ): Flow<List<ChatMessage>> = dao.observe(deckId.value, cardId.value).map { rows -> rows.map { it.toDomain() } }

        override suspend fun append(
            deckId: DeckId,
            cardId: CardId,
            role: ChatMessage.Role,
            text: String,
        ) {
            val rowId = checkNotNull(dao.cardRowId(deckId.value, cardId.value)) { "the card of the chat is not stored" }
            dao.insert(ChatMessageEntity(cardRowId = rowId, role = role, text = text, createdAt = clock.instant()))
        }

        override suspend fun clear(
            deckId: DeckId,
            cardId: CardId,
        ) {
            dao.cardRowId(deckId.value, cardId.value)?.let { dao.clear(it) }
        }
    }
