package de.vikueb.dlrglernen.data.settings

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class DataStorePendingUploadsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, "ai_settings.preferences_pb")
    private val noon = Instant.parse("2026-12-21T12:00:00Z")

    private fun TestScope.preferences() = DataStoreAiSettings.preferences(backgroundScope) { file }

    @Test
    fun recordsAndForgetsUploadIdsWithTheirUploadTime() =
        runTest {
            val uploads = DataStorePendingUploads(preferences())
            assertThat(uploads.all()).isEmpty()
            uploads.add("file_1", noon)
            uploads.add("file_2", noon.plusSeconds(60))
            uploads.remove("file_1")
            assertThat(uploads.all()).containsExactly("file_2", noon.plusSeconds(60))
        }

    @Test
    fun anEntryWithoutATimeIsKeptWithoutOne() =
        runTest {
            val preferences = preferences()
            preferences.edit { it[stringSetPreferencesKey("pending_upload_ids")] = setOf("file_old") }
            val uploads = DataStorePendingUploads(preferences)
            assertThat(uploads.all()).containsExactly("file_old", null)
            uploads.remove("file_old")
            assertThat(uploads.all()).isEmpty()
        }

    @Test
    fun aCorruptFileMeansNoPendingUploads() =
        runTest {
            file.writeBytes(byteArrayOf(1, 2, 3, 4))
            assertThat(DataStorePendingUploads(preferences()).all()).isEmpty()
        }
}
