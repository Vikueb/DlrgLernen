package de.vikueb.dlrglernen.data.repository

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.NOW
import de.vikueb.dlrglernen.data.access
import de.vikueb.dlrglernen.data.deck
import de.vikueb.dlrglernen.data.inMemoryDatabase
import de.vikueb.dlrglernen.data.qa
import de.vikueb.dlrglernen.data.rowCount
import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
import de.vikueb.dlrglernen.domain.model.ChatMessage.Status
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class RoomChatRepositoryTest {
    private val db = inMemoryDatabase()
    private val decks = RoomDeckRepository(db.access())
    private val chats = RoomChatRepository(db.access(), Clock.fixed(NOW, ZoneOffset.UTC))
    private val sanA = DeckId("san-a")
    private val card = CardId("1")

    @After
    fun closeDb() = db.close()

    @Test
    fun storesQuestionAndAnswerAsOnePairOldestFirst() =
        runTest {
            decks.create(deck(qa("1"), qa("2")))

            chats.observe(sanA, card).test {
                assertThat(awaitItem()).isEmpty()
                chats.appendExchange(sanA, card, "Warum 112?", "Weil …", Status.COMPLETE)
                assertThat(awaitItem())
                    .containsExactly(ChatMessage(Role.USER, "Warum 112?", NOW), ChatMessage(Role.ASSISTANT, "Weil …", NOW))
                    .inOrder()
                chats.appendExchange(sanA, card, "Und dann?", "Abgebr", Status.STOPPED)
                assertThat(awaitItem().map { it.text to it.status })
                    .containsExactly(
                        "Warum 112?" to Status.COMPLETE,
                        "Weil …" to Status.COMPLETE,
                        "Und dann?" to Status.COMPLETE,
                        "Abgebr" to Status.STOPPED,
                    ).inOrder()
            }
            assertThat(chats.observe(sanA, CardId("2")).first()).isEmpty()
        }

    @Test
    fun anAnswerKeepsThePassagesItWasGivenWith() =
        runTest {
            decks.create(deck(qa("1")))
            val passages = listOf(PassageRef(7, "S. 32", "San A", "Die stabile Seitenlage …"))

            chats.appendExchange(sanA, card, "Seitenlage?", "Siehe (S. 32).", Status.COMPLETE, passages)
            chats.appendExchange(sanA, card, "Und sonst?", "Nichts gefunden.", Status.COMPLETE, emptyList())
            chats.appendExchange(sanA, card, "Ohne Unterlage", "Gut.", Status.COMPLETE)

            val messages = chats.observe(sanA, card).first()
            assertThat(messages.map { it.passages })
                .containsExactly(null, passages, null, emptyList<PassageRef>(), null, null)
                .inOrder()
        }

    @Test
    fun keepsOnlyTheNewestMessagesPerCard() =
        runTest {
            decks.create(deck(qa("1"), qa("2")))
            chats.appendExchange(sanA, CardId("2"), "andere Karte", "bleibt", Status.COMPLETE)

            repeat(ChatLimits.MAX_STORED_MESSAGES / 2 + 1) { chats.appendExchange(sanA, card, "q$it", "a$it", Status.COMPLETE) }

            val messages = chats.observe(sanA, card).first()
            assertThat(messages).hasSize(ChatLimits.MAX_STORED_MESSAGES)
            assertThat(messages.first().text).isEqualTo("q1")
            assertThat(messages.last().text).isEqualTo("a${ChatLimits.MAX_STORED_MESSAGES / 2}")
            assertThat(chats.observe(sanA, CardId("2")).first()).hasSize(2)
        }

    @Test
    fun removesTheLastQuestionWithItsAnswerAndPassages() =
        runTest {
            decks.create(deck(qa("1"), qa("2")))
            val passages = listOf(PassageRef(7, "S. 32", "San A", "Die stabile Seitenlage …"))
            chats.appendExchange(sanA, card, "erste", "bleibt", Status.COMPLETE)
            chats.appendExchange(sanA, card, "zweite", "weg", Status.COMPLETE, passages)
            chats.appendExchange(sanA, CardId("2"), "zweite", "andere Karte", Status.COMPLETE)

            assertThat(chats.removeLastExchange(sanA, card, "zweite")).isTrue()

            assertThat(chats.observe(sanA, card).first().map { it.text }).containsExactly("erste", "bleibt").inOrder()
            assertThat(chats.observe(sanA, CardId("2")).first()).hasSize(2)
            assertThat(db.rowCount("chat_messages")).isEqualTo(4)
        }

    @Test
    fun removesNothingIfTheLastQuestionIsAnotherOne() =
        runTest {
            decks.create(deck(qa("1")))
            chats.appendExchange(sanA, card, "erste", "a", Status.COMPLETE)
            chats.appendExchange(sanA, card, "zweite", "b", Status.COMPLETE)

            assertThat(chats.removeLastExchange(sanA, card, "erste")).isFalse()
            assertThat(chats.removeLastExchange(sanA, CardId("unbekannt"), "zweite")).isFalse()

            assertThat(chats.observe(sanA, card).first()).hasSize(4)
        }

    @Test
    fun removesNothingFromAnEmptyChat() =
        runTest {
            decks.create(deck(qa("1")))
            assertThat(chats.removeLastExchange(sanA, card, "erste")).isFalse()
        }

    @Test
    fun clearsOnlyTheChatOfOneCard() =
        runTest {
            decks.create(deck(qa("1"), qa("2")))
            chats.appendExchange(sanA, card, "a", "b", Status.COMPLETE)
            chats.appendExchange(sanA, CardId("2"), "c", "d", Status.COMPLETE)

            chats.clear(sanA, card)

            assertThat(chats.observe(sanA, card).first()).isEmpty()
            assertThat(chats.observe(sanA, CardId("2")).first()).hasSize(2)
        }

    @Test
    fun clearsAllChatsOfAllDecks() =
        runTest {
            decks.create(deck(qa("1")))
            decks.create(deck(qa("x"), id = "rs", title = "RS"))
            chats.appendExchange(sanA, card, "a", "b", Status.COMPLETE)
            chats.appendExchange(DeckId("rs"), CardId("x"), "c", "d", Status.COMPLETE)

            chats.clearAll()

            assertThat(db.rowCount("chat_messages")).isEqualTo(0)
        }

    @Test
    fun observesWhichCardsHaveAChat() =
        runTest {
            decks.create(deck(qa("1"), qa("2"), qa("3")))
            decks.create(deck(qa("1"), id = "rs", title = "RS"))

            chats.observeCardsWithChat(sanA).test {
                assertThat(awaitItem()).isEmpty()
                chats.appendExchange(sanA, card, "a", "b", Status.COMPLETE)
                assertThat(awaitItem()).containsExactly(card)
                chats.appendExchange(DeckId("rs"), card, "a", "b", Status.COMPLETE)
                chats.appendExchange(sanA, CardId("3"), "a", "b", Status.TRUNCATED)
                assertThat(awaitItem()).containsExactly(card, CardId("3"))
            }
        }

    @Test
    fun countsTheCardsWithAChat() =
        runTest {
            decks.create(deck(qa("1"), qa("2")))
            decks.create(deck(qa("1"), id = "rs", title = "RS"))
            chats.appendExchange(sanA, card, "a", "b", Status.COMPLETE)
            chats.appendExchange(sanA, card, "c", "d", Status.COMPLETE)
            chats.appendExchange(DeckId("rs"), card, "a", "b", Status.COMPLETE)

            assertThat(chats.observeChatCount().first()).isEqualTo(2)
        }

    @Test
    fun countsTheMessagesOfOneCard() =
        runTest {
            decks.create(deck(qa("1"), qa("2")))
            chats.observeMessageCount(sanA, card).test {
                assertThat(awaitItem()).isEqualTo(0)
                chats.appendExchange(sanA, card, "a", "b", Status.COMPLETE)
                assertThat(awaitItem()).isEqualTo(2)
                chats.appendExchange(sanA, CardId("2"), "a", "b", Status.COMPLETE)
                expectNoEvents()
            }
        }

    @Test
    fun refusesToAppendToAnUnknownCard() =
        runTest {
            assertThat(runCatching { chats.appendExchange(sanA, card, "a", "b", Status.COMPLETE) }.isFailure).isTrue()
            assertThat(db.rowCount("chat_messages")).isEqualTo(0)
        }

    @Test
    fun refusesBlankQuestionsOrAnswers() =
        runTest {
            decks.create(deck(qa("1")))

            assertThat(runCatching { chats.appendExchange(sanA, card, " ", "a", Status.COMPLETE) }.isFailure).isTrue()
            assertThat(runCatching { chats.appendExchange(sanA, card, "q", "\u200B\n", Status.STOPPED) }.isFailure).isTrue()
            assertThat(db.rowCount("chat_messages")).isEqualTo(0)
        }

    @Test
    fun cutsOverlongAnswersAndMarksThemTruncated() =
        runTest {
            decks.create(deck(qa("1")))

            chats.appendExchange(sanA, card, "q", "a".repeat(ChatLimits.MAX_ANSWER_CHARS + 1), Status.COMPLETE)

            val answer = chats.observe(sanA, card).first().last()
            assertThat(answer.text).hasLength(ChatLimits.MAX_ANSWER_CHARS)
            assertThat(answer.status).isEqualTo(Status.TRUNCATED)
        }
}
