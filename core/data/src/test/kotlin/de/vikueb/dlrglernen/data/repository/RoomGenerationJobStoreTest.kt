package de.vikueb.dlrglernen.data.repository

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.FakeEncryptor
import de.vikueb.dlrglernen.data.NOW
import de.vikueb.dlrglernen.data.access
import de.vikueb.dlrglernen.data.inMemoryDatabase
import de.vikueb.dlrglernen.data.qa
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.generation.CardMix
import de.vikueb.dlrglernen.domain.generation.GenerationJob
import de.vikueb.dlrglernen.domain.generation.JobDocument
import de.vikueb.dlrglernen.domain.generation.JobProgress
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class RoomGenerationJobStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val db = inMemoryDatabase()
    private val clock = SteppingClock(NOW)
    private val encryptor = FakeEncryptor()
    private val file by lazy { File(folder.root, "generation/document.bin") }
    private val store by lazy { RoomGenerationJobStore(db.access(), EncryptedJobDocument(file, encryptor), clock, Dispatchers.IO) }

    @After
    fun closeDb() = db.close()

    private val mc =
        qa("2").copy(
            content = MultipleChoice("Wie tief?", listOf("5–6 cm", "2 cm"), setOf(0), "Etwa ein Drittel"),
            provenance = Provenance.AI,
            sourceReference = "S. 21",
            contentFlags = listOf(ContentFlag(ContentFlag.Severity.WARNING, "Leitlinie prüfen", Provenance.AI)),
        )

    private val job =
        GenerationJob(
            DeckId("skript"),
            "Skript",
            DeckCategory.SANITAETSWESEN,
            existing = null,
            existingTitle = null,
            AiSelection(AiProvider.GEMINI, AiModelChoice.BALANCED),
            CardMix.MOSTLY_MC,
            JobDocument("Skript.pdf", pages = 48),
            chunks = 3,
            JobProgress(),
            NOW,
        )

    private val pdf = "%PDF-1.7 Herzdruckmassage".toByteArray()

    @Test
    fun aJobIsStoredWithItsDocumentAndExtendedChunkByChunk() =
        runTest {
            store.start(job, pdf)
            assertThat(store.job()).isEqualTo(job)
            assertThat(store.document()).isEqualTo(pdf)

            val first =
                JobProgress(
                    1,
                    listOf(qa("1")),
                    rejected = 1,
                    duplicates = 0,
                    skipped = emptyList(),
                    skippedSections = 0,
                    incomplete = listOf(1),
                )
            store.record(first)
            val second = JobProgress(2, listOf(qa("1"), mc), 1, 2, listOf(21..40, 61..61), 1, listOf(1, 2))
            store.record(second)

            assertThat(store.job()).isEqualTo(job.copy(progress = second))
        }

    @Test
    fun theDocumentIsOnlyStoredEncrypted() =
        runTest {
            store.start(job, pdf)
            assertThat(file.exists()).isTrue()
            assertThat(file.readBytes().decodeToString()).doesNotContain("Herzdruckmassage")
        }

    @Test
    fun aNewJobReplacesTheOldOneAndDiscardingDeletesEverything() =
        runTest {
            store.start(job, pdf)
            store.record(JobProgress(1, listOf(qa("1"))))
            val other =
                job.copy(
                    deckId = DeckId("anderes"),
                    existing = DeckId("san-a"),
                    existingTitle = "San A",
                    document = JobDocument("x.md", chars = 4),
                )
            store.start(other, "Text".toByteArray())
            assertThat(store.job()).isEqualTo(other)
            assertThat(store.document()!!.decodeToString()).isEqualTo("Text")

            store.discard()

            assertThat(store.job()).isNull()
            assertThat(store.document()).isNull()
            assertThat(file.exists()).isFalse()
        }

    @Test
    fun theDeckListSeesTheJobAndItsProgress() =
        runTest {
            store.observe().test {
                assertThat(awaitItem()).isNull()
                store.start(job, pdf)
                assertThat(awaitItem()).isEqualTo(JobSummary("Skript", 0, 3, 0))
                store.record(JobProgress(1, listOf(qa("1"), qa("3"))))
                // The job row and the cards change in one transaction, but Room may report each table on its own.
                while (true) if (awaitItem() == JobSummary("Skript", 1, 3, 2)) break
                store.discard()
                while (true) if (awaitItem() == null) break
            }
        }

    @Test
    fun aJobExpiresAfterSevenDays() =
        runTest {
            store.start(job, pdf)
            clock.now += GenerationJob.MAX_AGE.minusMinutes(1)
            assertThat(store.job()).isNotNull()

            clock.now += Duration.ofMinutes(2)

            store.observe().test { assertThat(awaitItem()).isNull() }
            assertThat(store.job()).isNull()
            assertThat(file.exists()).isFalse()
        }

    @Test
    fun aDocumentThatCannotBeDecryptedAnyMoreDropsTheJob() =
        runTest {
            store.start(job, pdf)
            val otherKey = RoomGenerationJobStore(db.access(), EncryptedJobDocument(file, FakeEncryptor(key = 2)), clock, Dispatchers.IO)

            assertThat(otherKey.document()).isNull()

            assertThat(otherKey.job()).isNull()
            assertThat(file.exists()).isFalse()
        }

    @Test
    fun aMissingDocumentDropsTheJob() =
        runTest {
            store.start(job, pdf)
            file.delete()
            assertThat(store.document()).isNull()
            assertThat(store.job()).isNull()
        }

    @Test
    fun aDocumentWithoutAJobIsDeleted() =
        runTest {
            // Left behind, e.g. by a crash between storing the document and the job.
            file.parentFile!!.mkdirs()
            file.writeText("encrypted")
            File(file.parentFile, "document.bin.tmp").writeText("half")

            assertThat(store.job()).isNull()

            assertThat(file.exists()).isFalse()
            assertThat(File(file.parentFile, "document.bin.tmp").exists()).isFalse()
        }
}

/** A clock the test moves on. */
private class SteppingClock(
    var now: Instant,
) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?) = this

    override fun instant() = now
}
