package de.vikueb.dlrglernen.ui.generate

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.generation.JobDocument
import de.vikueb.dlrglernen.ui.importing.SourceDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CacheJobDocumentFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val files by lazy { CacheJobDocumentFiles(folder.root, Dispatchers.IO) }

    @Test
    fun aPdfComesBackAsANewPrivateCopyWithARandomName() =
        runTest {
            val original = folder.newFile("skript.pdf").apply { writeText("%PDF-1.7 Inhalt") }
            val bytes = files.bytes(SourceDocument.Pdf("Skript.pdf", original, 8))

            val restored = files.restore(JobDocument("Skript.pdf", pages = 8), bytes) as SourceDocument.Pdf

            assertThat(restored.name).isEqualTo("Skript.pdf")
            assertThat(restored.pageCount).isEqualTo(8)
            assertThat(restored.file.readText()).isEqualTo("%PDF-1.7 Inhalt")
            assertThat(restored.file.parentFile).isEqualTo(File(folder.root, "import"))
            assertThat(restored.file.name).matches("[0-9a-f-]{36}\\.pdf")
        }

    @Test
    fun aTextComesBackAsText() =
        runTest {
            val bytes = files.bytes(SourceDocument.Text("Notiz.md", "Herzdruckmassage: 5–6 cm"))
            assertThat(files.restore(JobDocument("Notiz.md", chars = 24), bytes))
                .isEqualTo(SourceDocument.Text("Notiz.md", "Herzdruckmassage: 5–6 cm"))
        }
}
