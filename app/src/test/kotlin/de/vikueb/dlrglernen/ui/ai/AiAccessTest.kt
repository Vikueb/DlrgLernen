package de.vikueb.dlrglernen.ui.ai

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.testing.FakeOnDeviceModels
import de.vikueb.dlrglernen.testing.FakeSecretStore
import de.vikueb.dlrglernen.testing.TEST_GEMINI_KEY
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AiAccessTest {
    private val secrets = FakeSecretStore()
    private val models = FakeOnDeviceModels()
    private val access = AiAccess(secrets, models)

    @Test
    fun aCloudProviderIsReadyWithAKey() =
        runTest {
            access.readiness(AiProvider.GEMINI).test {
                assertThat(awaitItem()).isEqualTo(AiReadiness.NEEDS_KEY)
                secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
                assertThat(awaitItem()).isEqualTo(AiReadiness.READY)
            }
        }

    @Test
    fun theOnDeviceProviderIsReadyWithAnInstalledModel() =
        runTest {
            access.readiness(AiProvider.ON_DEVICE).test {
                assertThat(awaitItem()).isEqualTo(AiReadiness.NEEDS_MODEL)
                models.current.value = OnDeviceModelState.Downloading(OnDeviceModel.E4B, 10)
                expectNoEvents()
                models.current.value = OnDeviceModelState.Installed(OnDeviceModel.E4B)
                assertThat(awaitItem()).isEqualTo(AiReadiness.READY)
                models.current.value = OnDeviceModelState.Unsupported
                assertThat(awaitItem()).isEqualTo(AiReadiness.UNSUPPORTED)
            }
        }

    @Test
    fun unreadableStateIsNotReady() =
        runTest {
            val broken = FakeOnDeviceModels(states = flow { throw IllegalStateException("disk") })

            assertThat(AiAccess(secrets, broken).readiness(AiProvider.ON_DEVICE).first()).isEqualTo(AiReadiness.NEEDS_MODEL)
        }
}
