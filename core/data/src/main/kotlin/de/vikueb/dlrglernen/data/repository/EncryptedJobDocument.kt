package de.vikueb.dlrglernen.data.repository

import androidx.core.util.AtomicFile
import de.vikueb.dlrglernen.security.StreamEncryptor
import de.vikueb.dlrglernen.security.UndecryptableStreamException
import timber.log.Timber
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * The document of the resumable generation job, encrypted as a stream with [encryptor] (its own Keystore-wrapped
 * keyset) in [file] (app-private, excluded from backups), so even a large PDF never has to fit into memory. Blocking:
 * call it off the main thread.
 */
internal class EncryptedJobDocument(
    file: File,
    private val encryptor: StreamEncryptor,
) {
    private val atomicFile = AtomicFile(file)

    fun exists() = atomicFile.baseFile.isFile

    /** Writes the document [write] streams, atomically: a crash or failure leaves the old file or none. */
    fun write(write: (OutputStream) -> Unit) {
        val parent = checkNotNull(atomicFile.baseFile.parentFile)
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("cannot create the job folder")
        val stream = atomicFile.startWrite()
        var written = false
        try {
            // Closing the encrypting stream finishes the ciphertext; the file stays open for AtomicFile to sync.
            encryptor.encrypting(KeepOpen(stream), ASSOCIATED_DATA).use(write)
            written = true
        } finally {
            if (written) atomicFile.finishWrite(stream) else atomicFile.failWrite(stream)
        }
    }

    /** The document as [read] takes it, or null if it is missing or can never be decrypted (another key, damaged). */
    fun <T> read(read: (InputStream) -> T): T? {
        if (!exists()) return null
        return try {
            atomicFile.openRead().use { encryptor.decrypting(it, ASSOCIATED_DATA).use(read) }
        } catch (e: UndecryptableStreamException) {
            Timber.w(e, "The job document cannot be decrypted")
            null
        }
    }

    fun delete() = atomicFile.delete()

    private class KeepOpen(
        out: OutputStream,
    ) : FilterOutputStream(out) {
        override fun write(
            b: ByteArray,
            off: Int,
            len: Int,
        ) = out.write(b, off, len)

        override fun close() = flush()
    }

    private companion object {
        val ASSOCIATED_DATA = "generation-job-document".toByteArray()
    }
}
