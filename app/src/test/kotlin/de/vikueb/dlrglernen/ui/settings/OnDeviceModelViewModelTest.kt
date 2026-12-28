package de.vikueb.dlrglernen.ui.settings

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.testing.FakeOnDeviceModels
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class OnDeviceModelViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    @Test
    fun offersTheSuitedModelOverWifiAndTheSmallerOneAsAlternative() =
        runTest {
            val models = FakeOnDeviceModels(OnDeviceModel.E4B)
            val viewModel = OnDeviceModelViewModel(models)

            viewModel.state.test {
                val state = expectMostRecentItem()
                assertThat(state.model).isEqualTo(OnDeviceModelState.Absent(OnDeviceModel.E4B))
                assertThat(state.wifiOnly).isTrue()
                assertThat(state.alternatives).containsExactly(OnDeviceModel.E2B)

                viewModel.setWifiOnly(false)
                assertThat(awaitItem().wifiOnly).isFalse()
            }
            viewModel.download(OnDeviceModel.E4B)
            viewModel.cancel()
            viewModel.delete()
            assertThat(models.calls).containsExactly("download E4B wifiOnly=false", "cancel", "delete").inOrder()
        }

    @Test
    fun aSmallerDeviceGetsNoLargerAlternative() =
        runTest {
            val viewModel = OnDeviceModelViewModel(FakeOnDeviceModels(OnDeviceModel.E2B))

            viewModel.state.test {
                assertThat(expectMostRecentItem().alternatives).isEmpty()
            }
        }

    @Test
    fun theInstalledModelOffersTheOtherOne() =
        runTest {
            val models = FakeOnDeviceModels(OnDeviceModel.E4B)
            models.current.value = OnDeviceModelState.Installed(OnDeviceModel.E2B)

            OnDeviceModelViewModel(models).state.test {
                assertThat(expectMostRecentItem().alternatives).containsExactly(OnDeviceModel.E4B)
            }
        }

    @Test
    fun aDownloadOffersNoAlternative() =
        runTest {
            val models = FakeOnDeviceModels(OnDeviceModel.E4B)
            models.current.value = OnDeviceModelState.Downloading(OnDeviceModel.E4B, 0)

            OnDeviceModelViewModel(models).state.test {
                assertThat(expectMostRecentItem().alternatives).isEmpty()
            }
        }
}
