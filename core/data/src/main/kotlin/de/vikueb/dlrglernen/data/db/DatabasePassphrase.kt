package de.vikueb.dlrglernen.data.db

import de.vikueb.dlrglernen.security.Encryptor
import java.io.File
import java.security.GeneralSecurityException
import java.security.SecureRandom

/**
 * The SQLCipher passphrase: random bytes stored encrypted in [file] (which belongs in `noBackupFilesDir`).
 * A new passphrase always means a new database: when none is stored or it can no longer be decrypted (e.g. the
 * Keystore key was lost), [obtain] first calls `resetDatabase`, since the old database could not be opened.
 */
class DatabasePassphrase(
    private val file: File,
    private val encryptor: Encryptor,
    private val random: SecureRandom = SecureRandom(),
) {
    fun obtain(resetDatabase: () -> Unit): ByteArray = read() ?: create(resetDatabase)

    private fun read(): ByteArray? =
        try {
            if (file.exists()) encryptor.decrypt(file.readBytes(), ASSOCIATED_DATA) else null
        } catch (_: GeneralSecurityException) {
            null
        }

    private fun create(resetDatabase: () -> Unit): ByteArray {
        resetDatabase()
        val passphrase = ByteArray(SIZE).also(random::nextBytes)
        val temp = File(file.path + ".tmp")
        temp.writeBytes(encryptor.encrypt(passphrase, ASSOCIATED_DATA))
        check(temp.renameTo(file)) { "cannot store the database passphrase" }
        return passphrase
    }

    private companion object {
        const val SIZE = 32
        val ASSOCIATED_DATA = "db_passphrase".encodeToByteArray()
    }
}
