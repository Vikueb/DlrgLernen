package de.vikueb.dlrglernen.ui.generate

import de.vikueb.dlrglernen.domain.generation.JobDocument
import de.vikueb.dlrglernen.ui.importing.SourceDocument
import de.vikueb.dlrglernen.ui.importing.newImportCopy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File

/** Turns a document into the bytes a resumable job keeps, and back. */
interface JobDocumentFiles {
    /** A PDF's bytes, or a text as UTF-8. */
    suspend fun bytes(document: SourceDocument): ByteArray

    /** The document of [info] from its [bytes]: a PDF as a new private copy (deleted like any other). */
    suspend fun restore(
        info: JobDocument,
        bytes: ByteArray,
    ): SourceDocument
}

/** [JobDocumentFiles] with the private PDF copies below [cacheDir], on [io]. */
class CacheJobDocumentFiles(
    private val cacheDir: File,
    private val io: CoroutineDispatcher,
) : JobDocumentFiles {
    override suspend fun bytes(document: SourceDocument): ByteArray =
        withContext(io) {
            when (document) {
                is SourceDocument.Pdf -> document.file.readBytes()
                is SourceDocument.Text -> document.text.encodeToByteArray()
            }
        }

    override suspend fun restore(
        info: JobDocument,
        bytes: ByteArray,
    ): SourceDocument =
        withContext(io) {
            val pages = info.pages
            if (pages == null) {
                SourceDocument.Text(info.name, bytes.decodeToString())
            } else {
                SourceDocument.Pdf(info.name, newImportCopy(cacheDir).apply { writeBytes(bytes) }, pages)
            }
        }
}
