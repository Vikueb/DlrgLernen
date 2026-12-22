package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.CardTutor
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ProviderRoutingTest {
    private val tutor =
        ProviderCardTutor(
            anthropic = CardTutor { flowOf(AiEvent.Delta("anthropic")) },
            gemini = CardTutor { flowOf(AiEvent.Delta("gemini")) },
        )

    @Test
    fun eachQuestionGoesToItsProvider() =
        runTest {
            assertThat(tutor.ask(request(model = AiModelChoice.FAST)).single()).isEqualTo(AiEvent.Delta("anthropic"))
            assertThat(tutor.ask(geminiRequest()).single()).isEqualTo(AiEvent.Delta("gemini"))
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
                )

            assertThat(verifier.verify(AiProvider.ANTHROPIC, TEST_KEY)).isNull()
            assertThat(verifier.verify(AiProvider.GEMINI, TEST_GEMINI_KEY)).isEqualTo(AiError.Unauthorized)
            assertThat(checked).containsExactly("anthropic ${TEST_KEY.suffix}", "gemini ${TEST_GEMINI_KEY.suffix}").inOrder()
        }
}
