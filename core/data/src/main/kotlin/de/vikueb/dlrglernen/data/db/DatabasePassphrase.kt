package de.vikueb.dlrglernen.data.db

import androidx.core.util.AtomicFile
import de.vikueb.dlrglernen.security.Encryptor
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.security.KeyLossSignal
import de.vikueb.dlrglernen.security.UndecryptableException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.SecureRandom

/**
 * The SQLCipher key: random bytes stored encrypted in [keyFile] (which belongs in `noBackupFilesDir`).
 *
 * Only "no key file and no database" is a first start. A key file that can no longer be decrypted, or a database
 * without a key file, means the database is lost: it is deleted (via [deleteDatabase], which must succeed) and the
 * loss is reported to [keyLoss] before a new key is created, and the files and folders [belonging] to the database
 * (e.g. the document of its resumable generation job) go with it. Any other error is thrown and changes nothing.
 */
class DatabasePassphrase(
    private val keyFile: File,
    private val databaseFile: File,
    private val encryptor: Encryptor,
    private val keyLoss: KeyLossSignal,
    private val random: SecureRandom = SecureRandom(),
    private val belonging: List<File> = emptyList(),
    private val deleteDatabase: () -> Boolean,
) {
    private val atomicKeyFile = AtomicFile(keyFile)

    /** The key in SQLCipher's raw form `x'<64 hex digits>'`, which skips its key derivation. Blocking. */
    fun obtain(): ByteArray = "x'${(read() ?: create()).toHexString()}'".encodeToByteArray()

    private fun read(): ByteArray? {
        val ciphertext =
            try {
                atomicKeyFile.readFully()
            } catch (_: FileNotFoundException) {
                if (databaseFile.exists()) resetDatabase()
                return null
            }
        return try {
            encryptor.decrypt(ciphertext, ASSOCIATED_DATA)
        } catch (_: UndecryptableException) {
            resetDatabase()
            null
        }
    }

    private fun resetDatabase() {
        keyLoss.report(KeyLoss.DATABASE)
        atomicKeyFile.delete()
        if (databaseFile.exists()) check(deleteDatabase()) { "cannot delete the database whose key was lost" }
        belonging.forEach(File::deleteRecursively)
    }

    private fun create(): ByteArray {
        val key = ByteArray(KEY_BYTES).also(random::nextBytes)
        val ciphertext = encryptor.encrypt(key, ASSOCIATED_DATA)
        val stream = atomicKeyFile.startWrite()
        try {
            stream.write(ciphertext)
            atomicKeyFile.finishWrite(stream)
        } catch (e: IOException) {
            atomicKeyFile.failWrite(stream)
            throw e
        }
        return key
    }

    private companion object {
        const val KEY_BYTES = 32
        val ASSOCIATED_DATA = "db_passphrase".encodeToByteArray()
    }
}
