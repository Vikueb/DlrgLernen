package de.vikueb.dlrglernen.ui.generate

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.generation.JobDocument
import de.vikueb.dlrglernen.ui.importing.SourceDocument
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

class CacheJobDocumentFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val files by lazy { CacheJobDocumentFiles(folder.root) }

    private fun bytes(document: SourceDocument) = ByteArrayOutputStream().also { files.write(document, it) }.toByteArray()

    @Test
    fun aPdfComesBackAsANewPrivateCopyWithARandomName() {
        val original = folder.newFile("skript.pdf").apply { writeText("%PDF-1.7 Inhalt") }
        val bytes = bytes(SourceDocument.Pdf("Skript.pdf", original, 8))

        val restored = files.restore(JobDocument("Skript.pdf", pages = 8), ByteArrayInputStream(bytes)) as SourceDocument.Pdf

        assertThat(restored.name).isEqualTo("Skript.pdf")
        assertThat(restored.pageCount).isEqualTo(8)
        assertThat(restored.file.readText()).isEqualTo("%PDF-1.7 Inhalt")
        assertThat(restored.file.parentFile).isEqualTo(File(folder.root, "import"))
        assertThat(restored.file.name).matches("[0-9a-f-]{36}\\.pdf")
    }

    @Test
    fun aTextComesBackAsText() {
        val bytes = bytes(SourceDocument.Text("Notiz.md", "Herzdruckmassage: 5–6 cm"))
        assertThat(files.restore(JobDocument("Notiz.md", chars = 24), ByteArrayInputStream(bytes)))
            .isEqualTo(SourceDocument.Text("Notiz.md", "Herzdruckmassage: 5–6 cm"))
    }

    @Test
    fun aCopyThatCannotBeReadToItsEndIsDeleted() {
        val failing =
            object : InputStream() {
                private var left = 3

                override fun read() = if (left-- > 0) 'x'.code else throw IOException("cannot be decrypted")
            }

        assertThrows(IOException::class.java) { files.restore(JobDocument("Skript.pdf", pages = 8), failing) }

        assertThat(File(folder.root, "import").listFiles().orEmpty()).isEmpty()
    }
}
