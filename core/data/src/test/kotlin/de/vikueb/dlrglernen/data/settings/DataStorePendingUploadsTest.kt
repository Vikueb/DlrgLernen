package de.vikueb.dlrglernen.data.settings

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiProvider.ANTHROPIC
import de.vikueb.dlrglernen.domain.ai.AiProvider.GEMINI
import de.vikueb.dlrglernen.domain.ai.AiProvider.OPENAI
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
            assertThat(uploads.all(ANTHROPIC)).isEmpty()
            uploads.add(ANTHROPIC, "file_1", noon)
            uploads.add(ANTHROPIC, "file_2", noon.plusSeconds(60))
            uploads.remove(ANTHROPIC, "file_1")
            assertThat(uploads.all(ANTHROPIC)).containsExactly("file_2", noon.plusSeconds(60))
        }

    @Test
    fun eachProviderKeepsItsOwnIds() =
        runTest {
            val uploads = DataStorePendingUploads(preferences())
            uploads.add(ANTHROPIC, "file_1", noon)
            uploads.add(GEMINI, "files/abc-123", noon)
            uploads.add(OPENAI, "file-Abc123", noon)
            assertThat(uploads.all(ANTHROPIC)).containsExactly("file_1", noon)
            assertThat(uploads.all(OPENAI)).containsExactly("file-Abc123", noon)
            assertThat(uploads.all(GEMINI)).containsExactly("files/abc-123", noon)
            uploads.remove(GEMINI, "file_1")
            uploads.remove(ANTHROPIC, "files/abc-123")
            assertThat(uploads.all(ANTHROPIC).keys).containsExactly("file_1")
            assertThat(uploads.all(GEMINI).keys).containsExactly("files/abc-123")
            assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).contains("pending_upload_ids_openai")
        }

    @Test
    fun anEntryWithoutATimeIsKeptWithoutOne() =
        runTest {
            val preferences = preferences()
            preferences.edit { it[stringSetPreferencesKey("pending_upload_ids")] = setOf("file_old") }
            val uploads = DataStorePendingUploads(preferences)
            // Recorded before the provider choice existed: Anthropic's.
            assertThat(uploads.all(ANTHROPIC)).containsExactly("file_old", null)
            assertThat(uploads.all(GEMINI)).isEmpty()
            uploads.remove(ANTHROPIC, "file_old")
            assertThat(uploads.all(ANTHROPIC)).isEmpty()
        }

    @Test
    fun aCorruptFileMeansNoPendingUploads() =
        runTest {
            file.writeBytes(byteArrayOf(1, 2, 3, 4))
            assertThat(DataStorePendingUploads(preferences()).all(GEMINI)).isEmpty()
        }
}
