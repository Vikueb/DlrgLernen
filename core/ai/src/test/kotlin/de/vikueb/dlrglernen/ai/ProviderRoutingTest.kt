package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.generation.GenerationEvent
import de.vikueb.dlrglernen.domain.generation.GenerationRequest
import de.vikueb.dlrglernen.domain.generation.GenerationSource
import de.vikueb.dlrglernen.domain.generation.UploadCleaner
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ProviderRoutingTest {
    private val tutor =
        ProviderCardTutor(
            anthropic = CardTutor { flowOf(AiEvent.Delta("anthropic")) },
            gemini = CardTutor { flowOf(AiEvent.Delta("gemini")) },
            openAi = CardTutor { flowOf(AiEvent.Delta("openai")) },
            onDevice = CardTutor { flowOf(AiEvent.Delta("on device")) },
        )

    @Test
    fun eachQuestionGoesToItsProvider() =
        runTest {
            assertThat(tutor.ask(request(model = AiModelChoice.FAST)).single()).isEqualTo(AiEvent.Delta("anthropic"))
            assertThat(tutor.ask(geminiRequest()).single()).isEqualTo(AiEvent.Delta("gemini"))
            assertThat(tutor.ask(openAiRequest()).single()).isEqualTo(AiEvent.Delta("openai"))
            val onDevice = request().copy(selection = AiSelection(AiProvider.ON_DEVICE, AiModelChoice.DEFAULT))
            assertThat(tutor.ask(onDevice).single()).isEqualTo(AiEvent.Delta("on device"))
        }

    @Test
    fun eachKeyIsCheckedByItsProvider() =
        runTest {
            val checked = mutableListOf<String>()
            val verifier =
                ProviderKeyVerifier(
                    anthropic = {
                        checked += "anthropic ${it.suffix}"
                        null
                    },
                    gemini = {
                        checked += "gemini ${it.suffix}"
                        AiError.Unauthorized
                    },
                    openAi = {
                        checked += "openai ${it.suffix}"
                        AiError.Billing
                    },
                )

            assertThat(verifier.verify(AiProvider.ANTHROPIC, TEST_KEY)).isNull()
            assertThat(verifier.verify(AiProvider.GEMINI, TEST_GEMINI_KEY)).isEqualTo(AiError.Unauthorized)
            assertThat(verifier.verify(AiProvider.OPENAI, TEST_OPENAI_KEY)).isEqualTo(AiError.Billing)
            assertThat(verifier.verify(AiProvider.ON_DEVICE, TEST_KEY)).isEqualTo(AiError.InvalidRequest)
            assertThat(checked)
                .containsExactly("anthropic ${TEST_KEY.suffix}", "gemini ${TEST_GEMINI_KEY.suffix}", "openai ${TEST_OPENAI_KEY.suffix}")
                .inOrder()
        }

    @Test
    fun eachRunGoesToItsProvidersGenerator() =
        runTest {
            val generator =
                ProviderDeckGenerator(
                    anthropic = { flowOf(GenerationEvent.Failed(AiError.Unauthorized)) },
                    gemini = { flowOf(GenerationEvent.Failed(AiError.PaidTierRequired)) },
                    openAi = { flowOf(GenerationEvent.Failed(AiError.Billing)) },
                )

            fun run(provider: AiProvider) =
                generator.generate(GenerationRequest(GenerationSource.Text("x"), DeckId("d"), AiSelection(provider, AiModelChoice.FAST)))

            assertThat(run(AiProvider.ANTHROPIC).single()).isEqualTo(GenerationEvent.Failed(AiError.Unauthorized))
            assertThat(run(AiProvider.GEMINI).single()).isEqualTo(GenerationEvent.Failed(AiError.PaidTierRequired))
            assertThat(run(AiProvider.OPENAI).single()).isEqualTo(GenerationEvent.Failed(AiError.Billing))
            assertThat(run(AiProvider.ON_DEVICE).single()).isEqualTo(GenerationEvent.Failed(AiError.InvalidRequest))
        }

    @Test
    fun oneProvidersFailingCleanUpDoesNotStopTheOthers() =
        runTest {
            val cleaned = mutableListOf<String>()
            val cleaner =
                ProviderUploadCleaner(
                    listOf(
                        UploadCleaner { error("store broken") },
                        UploadCleaner { cleaned += "gemini" },
                    ),
                )

            cleaner.clean()

            assertThat(cleaned).containsExactly("gemini")
        }
}
