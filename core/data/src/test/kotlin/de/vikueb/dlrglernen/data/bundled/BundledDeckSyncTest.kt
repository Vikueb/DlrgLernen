package de.vikueb.dlrglernen.data.bundled

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.access
import de.vikueb.dlrglernen.data.inMemoryDatabase
import de.vikueb.dlrglernen.data.repository.RoomDeckRepository
import de.vikueb.dlrglernen.domain.bundled.BundledDeckFile
import de.vikueb.dlrglernen.domain.bundled.BundledDeckSyncReport
import de.vikueb.dlrglernen.domain.bundled.SyncBundledDecks
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class BundledDeckSyncTest {
    private val db = inMemoryDatabase()
    private var reads = 0

    @After
    fun closeDb() = db.close()

    private fun syncReading(files: () -> List<BundledDeckFile>) =
        SyncBundledDecks({
            reads++
            files()
        }, RoomDeckRepository(db.access()), failOnInvalidFile = true)

    @Test
    fun runsOnceAndPublishesTheReport() =
        runTest {
            val sync = BundledDeckSync({ syncReading { listOf(BundledDeckFile("a.json", DECK)) } }, backgroundScope)
            assertThat(sync.state.value).isEqualTo(BundledDeckSync.State.Running)

            sync.start()
            sync.start()

            val done = sync.state.first { it != BundledDeckSync.State.Running }
            assertThat(
                done,
            ).isEqualTo(BundledDeckSync.State.Done(BundledDeckSyncReport(installed = listOf(DeckId("a")), assetIds = listOf(DeckId("a")))))
            assertThat(reads).isEqualTo(1)
        }

    @Test
    fun publishesAFailureInsteadOfThrowing() =
        runTest {
            val sync = BundledDeckSync({ syncReading { throw IOException("assets unreadable") } }, backgroundScope)

            sync.start()

            val failed = sync.state.first { it != BundledDeckSync.State.Running }
            assertThat((failed as BundledDeckSync.State.Failed).cause).isInstanceOf(IOException::class.java)
        }

    private companion object {
        const val DECK =
            """{"formatVersion": 1, "deck": {"id": "a", "title": "A", "version": 1},
            "cards": [{"type": "qa", "question": "Frage?", "answer": "Antwort", "provenance": "author"}]}"""
    }
}
