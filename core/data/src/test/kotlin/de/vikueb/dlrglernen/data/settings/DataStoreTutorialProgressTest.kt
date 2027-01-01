package de.vikueb.dlrglernen.data.settings

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.tutorial.TutorialStatus
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreTutorialProgressTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun nothingIsDecidedAtFirstAndThenTheStatusIsStoredByName() =
        runTest {
            val file = File(folder.root, "app_settings.preferences_pb")
            val progress = DataStoreTutorialProgress(DataStoreAiSettings.preferences(backgroundScope) { file })
            progress.status.test {
                assertThat(awaitItem()).isNull()
                progress.setStatus(TutorialStatus.PENDING)
                assertThat(awaitItem()).isEqualTo(TutorialStatus.PENDING)
                progress.setStatus(TutorialStatus.DONE)
                assertThat(awaitItem()).isEqualTo(TutorialStatus.DONE)
            }
            assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).contains("DONE")
        }
}
