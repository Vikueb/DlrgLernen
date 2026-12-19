package de.vikueb.dlrglernen.data.repository

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.NOW
import de.vikueb.dlrglernen.data.access
import de.vikueb.dlrglernen.data.deck
import de.vikueb.dlrglernen.data.inMemoryDatabase
import de.vikueb.dlrglernen.data.qa
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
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
    private val chats = RoomChatRepository(db.access(), Clock.fixed(NOW, ZoneOffset.UTC))
    private val sanA = DeckId("san-a")
    private val card = CardId("1")

    @After
    fun closeDb() = db.close()

    @Test
    fun appendsMessagesOldestFirstStampedByTheClock() =
        runTest {
            RoomDeckRepository(db.access()).create(deck(qa("1"), qa("2")))

            chats.observe(sanA, card).test {
                assertThat(awaitItem()).isEmpty()
                chats.append(sanA, card, Role.USER, "Warum 112?")
                assertThat(awaitItem()).containsExactly(ChatMessage(Role.USER, "Warum 112?", NOW))
                chats.append(sanA, card, Role.ASSISTANT, "Weil …")
                assertThat(awaitItem().map { it.role }).containsExactly(Role.USER, Role.ASSISTANT).inOrder()
            }
            assertThat(chats.observe(sanA, CardId("2")).first()).isEmpty()
        }

    @Test
    fun clearsOnlyTheChatOfOneCard() =
        runTest {
            RoomDeckRepository(db.access()).create(deck(qa("1"), qa("2")))
            chats.append(sanA, card, Role.USER, "a")
            chats.append(sanA, CardId("2"), Role.USER, "b")

            chats.clear(sanA, card)

            assertThat(chats.observe(sanA, card).first()).isEmpty()
            assertThat(chats.observe(sanA, CardId("2")).first()).hasSize(1)
        }

    @Test
    fun refusesToAppendToAnUnknownCard() =
        runTest {
            assertThat(runCatching { chats.append(sanA, card, Role.USER, "a") }.isFailure).isTrue()
        }
}
