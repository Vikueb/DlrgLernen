package de.vikueb.dlrglernen.data.settings

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreAnswerSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun nothingIsChosenUntilTheLearnerDoesAndThenItIsStoredByName() =
        runTest {
            val file = File(folder.root, "app_settings.preferences_pb")
            val settings = DataStoreAnswerSettings(DataStoreAiSettings.preferences(backgroundScope) { file })
            settings.answerInput.test {
                assertThat(awaitItem()).isNull()
                settings.setAnswerInput(AnswerInput.BUTTONS)
                assertThat(awaitItem()).isEqualTo(AnswerInput.BUTTONS)
            }
            assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).contains("BUTTONS")
        }
}
