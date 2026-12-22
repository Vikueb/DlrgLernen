package de.vikueb.dlrglernen.data.repository

import de.vikueb.dlrglernen.data.db.ChatMessageEntity
import de.vikueb.dlrglernen.data.db.DatabaseAccess
import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.ai.UntrustedText
import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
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

        override fun observeMessageCount(
            deckId: DeckId,
            cardId: CardId,
        ): Flow<Int> = db.observe { chatDao().observeMessageCount(deckId.value, cardId.value) }.distinctUntilChanged()

        override fun observeCardsWithChat(deckId: DeckId): Flow<Set<CardId>> =
            db
                .observe { chatDao().observeCardsWithChat(deckId.value) }
                .map { ids ->
                    ids.mapTo(mutableSetOf(), ::CardId)
                }.distinctUntilChanged()

        override fun observeChatCount(): Flow<Int> = db.observe { chatDao().observeChatCount() }.distinctUntilChanged()

        override suspend fun appendExchange(
            deckId: DeckId,
            cardId: CardId,
            question: String,
            answer: String,
            answerStatus: ChatMessage.Status,
            passages: List<PassageRef>?,
        ) {
            require(!UntrustedText.isBlank(question) && !UntrustedText.isBlank(answer)) { "question and answer must not be blank" }
            db.transaction {
                val rowId = checkNotNull(chatDao().cardRowId(deckId.value, cardId.value)) { "the card of the chat is not stored" }
                val now = clock.instant()
                val cut = answer.length > ChatLimits.MAX_ANSWER_CHARS
                val storedAnswer = if (cut) UntrustedText.sanitize(answer, ChatLimits.MAX_ANSWER_CHARS) else answer
                val status = if (cut) ChatMessage.Status.TRUNCATED else answerStatus
                chatDao().insert(
                    listOf(
                        ChatMessageEntity(
                            cardRowId = rowId,
                            role = Role.USER,
                            text = question,
                            createdAt = now,
                            status = ChatMessage.Status.COMPLETE,
                        ),
                        ChatMessageEntity(
                            cardRowId = rowId,
                            role = Role.ASSISTANT,
                            text = storedAnswer,
                            createdAt = now,
                            status = status,
                            passageRefs = passages,
                        ),
                    ),
                )
                chatDao().prune(rowId, ChatLimits.MAX_STORED_MESSAGES)
            }
        }

        override suspend fun removeLastExchange(
            deckId: DeckId,
            cardId: CardId,
            question: String,
        ): Boolean =
            db.transaction {
                val rowId = chatDao().cardRowId(deckId.value, cardId.value) ?: return@transaction false
                val (answer, asked) = chatDao().newest(rowId, 2).takeIf { it.size == 2 } ?: return@transaction false
                if (asked.role != Role.USER || asked.text != question || answer.role != Role.ASSISTANT) return@transaction false
                chatDao().delete(listOf(asked.id, answer.id))
                true
            }

        override suspend fun clear(
            deckId: DeckId,
            cardId: CardId,
        ) {
            db.transaction { chatDao().cardRowId(deckId.value, cardId.value)?.let { chatDao().clear(it) } }
        }

        override suspend fun clearAll() {
            db.transaction { chatDao().clearAll() }
        }
    }
