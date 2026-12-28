package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class OnDeviceCardTutorTest {
    private val model = File("model.litertlm")

    private class FakeLlm(
        val answer: (LocalConversation) -> Flow<String>,
    ) : LocalLlm {
        val asked = mutableListOf<LocalConversation>()
        var closed = false

        override fun answer(conversation: LocalConversation): Flow<String> {
            asked += conversation
            return answer.invoke(conversation)
        }

        override fun close() {
            closed = true
        }
    }

    private fun TestScope.tutor(
        llm: FakeLlm,
        file: File? = model,
        loads: MutableList<File> = mutableListOf(),
    ) = OnDeviceCardTutor(
        modelFile = { file },
        host =
            LocalLlmHost(
                loader = {
                    loads += it
                    llm
                },
                scope = backgroundScope,
            ),
    )

    @Test
    fun streamsTheAnswerWithoutMarkerLines() =
        runTest {
            val llm = FakeLlm { flowOf("Weil ", "es wirkt.\n", ":::abweichung\n", "Alt.\n", ":::\n") }

            val events = tutor(llm).ask(request()).toList()

            assertThat(events)
                .containsExactly(
                    AiEvent.Delta("Weil "),
                    AiEvent.Delta("es wirkt.\n"),
                    AiEvent.Delta("Alt.\n"),
                    AiEvent.Completed("Weil es wirkt.\nAlt.\n", truncated = false),
                ).inOrder()
            assertThat(llm.asked.single().system).isEqualTo(OnDevicePrompt.SYSTEM)
        }

    @Test
    fun withoutAModelNothingIsLoaded() =
        runTest {
            val loads = mutableListOf<File>()

            val events = tutor(FakeLlm { error("not used") }, file = null, loads = loads).ask(request()).toList()

            assertThat(events).containsExactly(AiEvent.Failed(AiError.ModelUnavailable))
            assertThat(loads).isEmpty()
        }

    @Test
    fun aModelThatCannotBeLoadedFails() =
        runTest {
            val tutor =
                OnDeviceCardTutor(
                    modelFile = { model },
                    host = LocalLlmHost(loader = { throw IOException("no memory") }, scope = backgroundScope),
                )

            assertThat(tutor.ask(request()).toList()).containsExactly(AiEvent.Failed(AiError.ModelUnavailable))
        }

    @Test
    fun anAnswerThatBreaksOffKeepsItsTextAsFailed() =
        runTest {
            val llm =
                FakeLlm {
                    flow {
                        emit("Teil")
                        throw IllegalStateException("engine")
                    }
                }

            assertThat(tutor(llm).ask(request()).toList())
                .containsExactly(AiEvent.Delta("Teil"), AiEvent.Failed(AiError.Unknown))
                .inOrder()
        }

    @Test
    fun anEmptyAnswerIsReported() =
        runTest {
            assertThat(tutor(FakeLlm { flowOf(" ", ":::\n") }).ask(request()).toList()).containsExactly(AiEvent.Failed(AiError.EmptyAnswer))
        }

    @Test
    fun theModelIsLoadedOnceAndReleasedWhenIdle() =
        runTest {
            val loads = mutableListOf<File>()
            val llm = FakeLlm { flowOf("Ja.") }
            val tutor = tutor(llm, loads = loads)

            tutor.ask(request()).toList()
            tutor.ask(request()).toList()
            assertThat(loads).containsExactly(model)
            assertThat(llm.closed).isFalse()

            advanceTimeBy(2.minutes + 1.seconds)
            assertThat(llm.closed).isTrue()
            tutor.ask(request()).toList()
            assertThat(loads).containsExactly(model, model)
        }

    @Test
    fun oneQuestionAtATime() =
        runTest {
            val started = CompletableDeferred<Unit>()
            val llm =
                FakeLlm {
                    flow {
                        started.complete(Unit)
                        emit("a")
                        awaitCancellation()
                    }
                }
            val tutor = tutor(llm)

            val first = launch { tutor.ask(request()).toList() }
            started.await()
            val second = launch { tutor.ask(request()).first() }
            advanceUntilIdle()
            assertThat(llm.asked).hasSize(1)

            first.cancel()
            advanceUntilIdle()
            assertThat(llm.asked).hasSize(2)
            second.cancel()
        }
}
