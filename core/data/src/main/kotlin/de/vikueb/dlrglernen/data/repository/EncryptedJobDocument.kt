package de.vikueb.dlrglernen.data.repository

import de.vikueb.dlrglernen.security.Encryptor
import de.vikueb.dlrglernen.security.UndecryptableException
import timber.log.Timber
import java.io.File
import java.io.IOException

/**
 * The document of the resumable generation job, encrypted with [encryptor] (Keystore-wrapped AEAD) in [file]
 * (app-private, excluded from backups). Blocking: call it off the main thread.
 */
internal class EncryptedJobDocument(
    private val file: File,
    private val encryptor: Encryptor,
) {
    fun exists() = file.isFile

    /** Writes [bytes] atomically: a crash leaves the old file or none, never half of one. */
    fun write(bytes: ByteArray) {
        val parent = checkNotNull(file.parentFile)
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("cannot create the job folder")
        val temporary = File(parent, file.name + ".tmp")
        temporary.writeBytes(encryptor.encrypt(bytes, ASSOCIATED_DATA))
        if (!temporary.renameTo(file)) {
            temporary.delete()
            throw IOException("cannot store the job document")
        }
    }

    /** The document, or null if it is missing or can never be decrypted (another key, damaged). */
    fun read(): ByteArray? {
        if (!file.isFile) return null
        return try {
            encryptor.decrypt(file.readBytes(), ASSOCIATED_DATA)
        } catch (e: UndecryptableException) {
            Timber.w(e, "The job document cannot be decrypted")
            null
        }
    }

    fun delete() {
        file.delete()
        File(file.parentFile, file.name + ".tmp").delete()
    }

    private companion object {
        val ASSOCIATED_DATA = "generation-job-document".toByteArray()
    }
}
