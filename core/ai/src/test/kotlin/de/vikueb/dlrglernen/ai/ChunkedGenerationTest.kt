package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.generation.GenerationEvent
import de.vikueb.dlrglernen.domain.generation.GenerationRequest
import de.vikueb.dlrglernen.domain.generation.GenerationSource
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File
import java.time.Duration

// Virtual time (currentTime, advanceTimeBy, runCurrent) is still experimental in kotlinx-coroutines-test.
@OptIn(ExperimentalCoroutinesApi::class)
class ChunkedGenerationTest {
    /** Answers each request with the next of [answers]: an [AiError] is thrown, a string is the JSON. */
    private class FakeBackend(
        vararg answers: Any,
    ) : GenerationBackend {
        private val answers = ArrayDeque(answers.toList())
        val asked = mutableListOf<GenerationChunk>()
        var uploads = 0
        val deleted = mutableListOf<String>()

        override suspend fun upload(pdf: GenerationSource.Pdf): String = "file-${++uploads}"

        override suspend fun record(fileId: String) = Unit

        override suspend fun delete(fileId: String) {
            deleted += fileId
        }

        override suspend fun ask(
            chunk: GenerationChunk,
            fileId: String?,
        ): ChunkAnswer {
            asked += chunk
            return when (val answer = answers.removeFirst()) {
                is AiError -> throw AiFailure(answer)
                is ChunkAnswer -> answer
                else -> ChunkAnswer.Json(answer as String)
            }
        }

        override fun errorOf(e: Exception): AiError = (e as AiFailure).error
    }

    private val noJitter = TransientRetry(jitter = { Duration.ZERO })

    private fun request(source: GenerationSource = GenerationSource.Text("Erster Satz.")) =
        GenerationRequest(source, DeckId("eigen"), AiSelection(AiProvider.GEMINI, AiModelChoice.BALANCED))

    private val cards = """{"cards": [${qa("Frage?")}]}"""

    private fun qa(question: String) = """{"type": "qa", "question": "$question", "answer": "Antwort"}"""

    @Test
    fun aTransientErrorIsRetriedAutomaticallyAfterTheServersHintWithoutANewUpload() =
        runTest {
            val backend = FakeBackend(AiError.RateLimited(Duration.ofSeconds(30)), cards)
            val pdf = GenerationSource.Pdf(File("unused.pdf"), 10)

            val events = flow { runGeneration(request(pdf), backend, noJitter) }.toList()

            assertThat(
                events,
            ).contains(GenerationEvent.ChunkRetrying(0, AiError.RateLimited(Duration.ofSeconds(30)), Duration.ofSeconds(30)))
            assertThat(events.last()).isEqualTo(GenerationEvent.Finished())
            assertThat(events.filterIsInstance<GenerationEvent.ChunkDone>().single().cards).hasSize(1)
            assertThat(backend.uploads).isEqualTo(1)
            assertThat(backend.deleted).containsExactly("file-1")
            assertThat(currentTime).isEqualTo(30_000)
        }

    @Test
    fun withoutAHintItWaitsLongerEachTimeAndPausesAfterThreeAttempts() =
        runTest {
            val backend = FakeBackend(AiError.Overloaded, AiError.Offline, AiError.RateLimited(null), AiError.Overloaded)

            val events = flow { runGeneration(request(), backend, noJitter) }.toList()

            assertThat(
                events.filterIsInstance<GenerationEvent.ChunkRetrying>().map { it.wait.seconds },
            ).containsExactly(5L, 10L, 20L).inOrder()
            assertThat(events.last()).isEqualTo(GenerationEvent.ChunkFailed(0, AiError.Overloaded))
            assertThat(backend.asked).hasSize(4)
            assertThat(currentTime).isEqualTo(35_000)
        }

    @Test
    fun aChunkStartsAgainAfterTheWaitAndEachChunkHasItsOwnAttempts() =
        runTest {
            val backend = FakeBackend(AiError.Overloaded, cards, AiError.Overloaded, AiError.Overloaded, AiError.Overloaded, cards)

            val events =
                flow {
                    runGeneration(request(GenerationSource.Text("Ein Absatz über Rettungsgriffe.\n\n".repeat(2_000))), backend, noJitter)
                }.toList()

            val started = events.filterIsInstance<GenerationEvent.ChunkStarted>().map { it.index }
            assertThat(started).containsExactly(0, 0, 1, 1, 1, 1).inOrder()
            assertThat(events.last()).isEqualTo(GenerationEvent.Finished())
        }

    @Test
    fun aTransientErrorInAHalfRetriesOnlyThatHalfNotTheTruncatedAnswerBefore() =
        runTest {
            val backend =
                FakeBackend(
                    ChunkAnswer.Truncated,
                    """{"cards": [${qa("Erste Hälfte?")}]}""",
                    AiError.Overloaded,
                    """{"cards": [${qa("Zweite Hälfte?")}]}""",
                )

            val events =
                flow {
                    runGeneration(request(GenerationSource.Text("Erster Absatz.\n\nZweiter Absatz.")), backend, noJitter)
                }.toList()

            // Each request is paid for: the truncated whole and the first half are not asked again.
            assertThat(backend.asked).hasSize(4)
            assertThat(backend.asked[3]).isEqualTo(backend.asked[2])
            assertThat(events).contains(GenerationEvent.ChunkRetrying(0, AiError.Overloaded, Duration.ofSeconds(5)))
            val done = events.filterIsInstance<GenerationEvent.ChunkDone>().single()
            assertThat(done.cards.map { (it.content as QuestionAnswer).question }).containsExactly("Erste Hälfte?", "Zweite Hälfte?")
            assertThat(done.incomplete).isFalse()
            assertThat(events.last()).isEqualTo(GenerationEvent.Finished())
        }

    @Test
    fun aHalfThatKeepsFailingFailsTheChunkAfterItsOwnAttempts() =
        runTest {
            val backend =
                FakeBackend(
                    ChunkAnswer.Truncated,
                    AiError.Overloaded,
                    AiError.Overloaded,
                    AiError.Overloaded,
                    AiError.Overloaded,
                )

            val events =
                flow {
                    runGeneration(request(GenerationSource.Text("Erster Absatz.\n\nZweiter Absatz.")), backend, noJitter)
                }.toList()

            assertThat(backend.asked).hasSize(5)
            assertThat(events.last()).isEqualTo(GenerationEvent.ChunkFailed(0, AiError.Overloaded))
        }

    @Test
    fun aLongHintOrAFinalErrorPausesAtOnce() =
        runTest {
            val long = AiError.RateLimited(Duration.ofSeconds(61))
            assertThat(flow { runGeneration(request(), FakeBackend(long), noJitter) }.toList().last())
                .isEqualTo(GenerationEvent.ChunkFailed(0, long))
            assertThat(flow { runGeneration(request(), FakeBackend(AiError.EmptyAnswer), noJitter) }.toList().last())
                .isEqualTo(GenerationEvent.ChunkFailed(0, AiError.EmptyAnswer))
            assertThat(flow { runGeneration(request(), FakeBackend(AiError.Unauthorized), noJitter) }.toList().last())
                .isEqualTo(GenerationEvent.ChunkFailed(0, AiError.Unauthorized))
            assertThat(currentTime).isEqualTo(0)
        }

    @Test
    fun theWaitHasUpToASecondOfJitterAndNoneWithoutRetries() {
        val retry = TransientRetry()
        repeat(20) {
            val wait = retry.waitBefore(0, AiError.Overloaded)!!
            assertThat(wait).isAtLeast(Duration.ofSeconds(5))
            assertThat(wait).isAtMost(Duration.ofSeconds(6))
        }
        assertThat(TransientRetry.NONE.waitBefore(0, AiError.Overloaded)).isNull()
    }

    @Test
    fun cancellingEndsTheWaitAndStillDeletesTheFile() =
        runTest {
            val backend = FakeBackend(AiError.Overloaded, cards)
            val events = mutableListOf<GenerationEvent>()
            val run =
                launch {
                    flow { runGeneration(request(GenerationSource.Pdf(File("unused.pdf"), 10)), backend, noJitter) }.collect {
                        events +=
                            it
                    }
                }
            runCurrent()
            assertThat(events.last()).isInstanceOf(GenerationEvent.ChunkRetrying::class.java)

            advanceTimeBy(1_000)
            run.cancel()
            run.join()

            assertThat(backend.asked).hasSize(1)
            assertThat(backend.deleted).containsExactly("file-1")
        }
}
