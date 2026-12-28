package de.vikueb.dlrglernen.ui.ai

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.testing.FakeAiSettings
import de.vikueb.dlrglernen.testing.FakeOnDeviceModels
import de.vikueb.dlrglernen.testing.FakeSecretStore
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.TEST_GEMINI_KEY
import de.vikueb.dlrglernen.testing.TEST_KEY
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class GenerationAccessViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val settings = FakeAiSettings()
    private val secrets = FakeSecretStore()
    private val viewModel = GenerationAccessViewModel(settings, AiAccess(secrets, FakeOnDeviceModels()))

    @Test
    fun aCloudProviderNeedsItsKey() =
        runTest {
            viewModel.state.test {
                settlesOn(GenerationAccess.NEEDS_KEY)
                secrets.key.value = TEST_KEY
                settlesOn(GenerationAccess.AVAILABLE)
            }
        }

    @Test
    fun followsTheChosenProvider() =
        runTest {
            secrets.key.value = TEST_KEY
            viewModel.state.test {
                settlesOn(GenerationAccess.AVAILABLE)
                settings.provider.value = AiProvider.GEMINI
                settlesOn(GenerationAccess.NEEDS_KEY)
                secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
                settlesOn(GenerationAccess.AVAILABLE)
            }
        }

    @Test
    fun theOnDeviceModelCannotCreateDecks() =
        runTest {
            viewModel.state.test {
                settings.provider.value = AiProvider.ON_DEVICE
                settlesOn(GenerationAccess.NOT_WITH_PROVIDER)
            }
        }

    /** Skips the initial guess until [expected]; times out if it never comes. */
    private suspend fun ReceiveTurbine<GenerationAccess>.settlesOn(expected: GenerationAccess) {
        while (awaitItem() != expected) continue
    }
}
