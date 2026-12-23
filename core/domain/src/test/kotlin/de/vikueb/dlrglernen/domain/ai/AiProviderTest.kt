package de.vikueb.dlrglernen.domain.ai

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AiProviderTest {
    @Test
    fun storedNamesAreStable() {
        assertThat(AiProvider.entries.map { it.name }).containsExactly("ANTHROPIC", "GEMINI", "OPENAI")
    }

    @Test
    fun existingInstallationsKeepAnthropic() {
        assertThat(AiProvider.DEFAULT).isEqualTo(AiProvider.ANTHROPIC)
        assertThat(AiProvider.fromStored(null)).isEqualTo(AiProvider.ANTHROPIC)
        assertThat(AiProvider.fromStored("MISTRAL")).isEqualTo(AiProvider.ANTHROPIC)
        assertThat(AiProvider.fromStored("GEMINI")).isEqualTo(AiProvider.GEMINI)
        assertThat(AiProvider.fromStored("OPENAI")).isEqualTo(AiProvider.OPENAI)
    }

    @Test
    fun selectionIsTheActiveProviderWithItsOwnModel() =
        runTest {
            val provider = MutableStateFlow(AiProvider.ANTHROPIC)
            val settings =
                object : AiSettings {
                    override val provider = provider

                    override fun model(provider: AiProvider) =
                        flowOf(if (provider == AiProvider.GEMINI) AiModelChoice.FAST else AiModelChoice.THOROUGH)

                    override suspend fun setProvider(provider: AiProvider) = error("not used")

                    override suspend fun setModel(
                        provider: AiProvider,
                        choice: AiModelChoice,
                    ) = error("not used")
                }

            settings.selection().test {
                assertThat(awaitItem()).isEqualTo(AiSelection(AiProvider.ANTHROPIC, AiModelChoice.THOROUGH))
                provider.value = AiProvider.GEMINI
                assertThat(awaitItem()).isEqualTo(AiSelection(AiProvider.GEMINI, AiModelChoice.FAST))
            }
        }
}
