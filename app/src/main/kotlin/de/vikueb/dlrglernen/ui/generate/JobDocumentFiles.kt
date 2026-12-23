package de.vikueb.dlrglernen.ui.generate

import de.vikueb.dlrglernen.domain.generation.JobDocument
import de.vikueb.dlrglernen.ui.importing.SourceDocument
import de.vikueb.dlrglernen.ui.importing.newImportCopy
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Streams a document into what a resumable job keeps, and back. Blocking: call it off the main thread. */
interface JobDocumentFiles {
    /** Writes a PDF's bytes, or a text as UTF-8, to [out]. */
    fun write(
        document: SourceDocument,
        out: OutputStream,
    )

    /**
     * The document of [info] read from [input]: a PDF as a new private copy (deleted like any other; a copy that
     * could not be read to its end is deleted at once).
     */
    fun restore(
        info: JobDocument,
        input: InputStream,
    ): SourceDocument
}

/** [JobDocumentFiles] with the private PDF copies below [cacheDir]. */
class CacheJobDocumentFiles(
    private val cacheDir: File,
) : JobDocumentFiles {
    override fun write(
        document: SourceDocument,
        out: OutputStream,
    ) {
        when (document) {
            is SourceDocument.Pdf -> document.file.inputStream().use { it.copyTo(out) }
            is SourceDocument.Text -> out.write(document.text.encodeToByteArray())
        }
    }

    override fun restore(
        info: JobDocument,
        input: InputStream,
    ): SourceDocument {
        val pages = info.pages ?: return SourceDocument.Text(info.name, input.readBytes().decodeToString())
        val copy = newImportCopy(cacheDir)
        try {
            copy.outputStream().use { input.copyTo(it) }
        } catch (e: IOException) {
            copy.delete()
            throw e
        }
        return SourceDocument.Pdf(info.name, copy, pages)
    }
}
