package de.vikueb.dlrglernen.data.settings

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStorePendingUploadsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, "ai_settings.preferences_pb")

    private fun TestScope.uploads() = DataStorePendingUploads(DataStoreAiSettings.preferences(backgroundScope) { file })

    @Test
    fun recordsAndForgetsUploadIds() =
        runTest {
            val uploads = uploads()
            assertThat(uploads.all()).isEmpty()
            uploads.add("file_1")
            uploads.add("file_2")
            uploads.remove("file_1")
            assertThat(uploads.all()).containsExactly("file_2")
        }

    @Test
    fun aCorruptFileMeansNoPendingUploads() =
        runTest {
            file.writeBytes(byteArrayOf(1, 2, 3, 4))
            assertThat(uploads().all()).isEmpty()
        }
}
