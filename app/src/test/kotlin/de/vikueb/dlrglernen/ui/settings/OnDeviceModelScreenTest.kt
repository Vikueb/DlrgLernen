package de.vikueb.dlrglernen.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.DownloadFailure
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OnDeviceModelScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions =
        object : OnDeviceModelActions {
            override fun download(model: OnDeviceModel) {
                calls += "download $model"
            }

            override fun cancel() {
                calls += "cancel"
            }

            override fun delete() {
                calls += "delete"
            }

            override fun setWifiOnly(wifiOnly: Boolean) {
                calls += "wifi $wifiOnly"
            }
        }
    private val runnable = listOf(OnDeviceModel.E4B, OnDeviceModel.E2B)

    private fun show(state: OnDeviceModelState) =
        compose.setThemed { OnDeviceModelScreen(OnDeviceModelUiState(state, runnable), actions, onBack = {}) }

    @Test
    fun offersTheDownloadWithItsSizeOverWifi() {
        show(OnDeviceModelState.Absent(OnDeviceModel.E4B))

        compose.onNodeWithText("Gemma 4 E4B").assertIsDisplayed()
        compose.onNodeWithText("Nur über WLAN herunterladen").assertIsOn().performClick()
        compose.onNodeWithText("Herunterladen (3,5 GB)").performClick()
        compose.onNodeWithText("Stattdessen Gemma 4 E2B laden", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("huggingface.co", substring = true).performScrollTo().assertIsDisplayed()
        assertThat(calls).containsExactly("wifi false", "download E4B", "download E2B").inOrder()
    }

    @Test
    fun mentionsTheSetupOnTheFirstStartAndItsSpace() {
        show(OnDeviceModelState.Installed(OnDeviceModel.E4B))

        compose.onNodeWithText("etwa 2\u00a0GB zusätzlich", substring = true).assertExists()
    }

    @Test
    fun showsTheProgressAndCancels() {
        show(OnDeviceModelState.Downloading(OnDeviceModel.E4B, 1_200_000_000))

        compose.onNodeWithText("1,2 GB von 3,5 GB").assertIsDisplayed()
        compose.onNodeWithText("Download abbrechen").performClick()
        assertThat(calls).containsExactly("cancel")
    }

    @Test
    fun saysWhenItWaitsForWifi() {
        show(OnDeviceModelState.Downloading(OnDeviceModel.E2B, 0, waiting = true))

        compose.onNodeWithText("Wartet auf eine Verbindung (bei „Nur über WLAN“ auf WLAN)").assertIsDisplayed()
    }

    @Test
    fun deletesTheInstalledModelAfterAsking() {
        show(OnDeviceModelState.Installed(OnDeviceModel.E4B))

        compose.onNodeWithText("Modell löschen").performClick()
        compose.onNodeWithText("Gibt 3,5 GB Speicher frei", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Löschen").performClick()
        assertThat(calls).containsExactly("delete")
    }

    @Test
    fun explainsAFailureAndRetries() {
        show(OnDeviceModelState.Failed(OnDeviceModel.E2B, DownloadFailure.NO_SPACE))

        compose.onNodeWithText("Nicht genug freier Speicher", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performClick()
        assertThat(calls).containsExactly("download E2B")
    }

    @Test
    fun anUnsuitedDeviceGetsTheReasonOnly() {
        compose.setThemed {
            OnDeviceModelScreen(OnDeviceModelUiState(OnDeviceModelState.Unsupported, emptyList()), actions, onBack = {})
        }

        compose.onNodeWithText("mindestens 6\u00a0GB Arbeitsspeicher", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Herunterladen", substring = true).assertDoesNotExist()
    }

    @Test
    fun isVerifiedBeforeUse() {
        show(OnDeviceModelState.Verifying(OnDeviceModel.E4B))

        compose.onNodeWithText("Wird geprüft …").assertIsDisplayed()
        compose.onNodeWithText("Nur über WLAN herunterladen").assertDoesNotExist()
    }

    @Test
    fun theSwitchShowsItsState() {
        compose.setThemed {
            OnDeviceModelScreen(
                OnDeviceModelUiState(OnDeviceModelState.Absent(OnDeviceModel.E2B), runnable, wifiOnly = false),
                actions,
                onBack = {},
            )
        }

        compose.onNodeWithText("Nur über WLAN herunterladen").assertIsOff()
    }
}
