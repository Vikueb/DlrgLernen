package de.vikueb.dlrglernen.security

import com.google.crypto.tink.Aead
import dagger.Lazy
import java.security.GeneralSecurityException

/**
 * Authenticated encryption for small secrets. Blocking (the first call may load the key): call it off the main thread. [associatedData] is authenticated but not encrypted: it binds a
 * ciphertext to its purpose (e.g. the entry name), so a ciphertext cannot be moved to another entry.
 */
interface Encryptor {
    fun encrypt(
        plaintext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray

    /**
     * @throws UndecryptableException if [ciphertext] was not made with the current key and [associatedData]. Other
     *   failures (e.g. the key cannot be loaded right now) are thrown as they are and say nothing about the data.
     */
    fun decrypt(
        ciphertext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray
}

/**
 * [Encryptor] backed by a Tink [Aead], loaded on first use; the Tink keyset handles key rotation (old keys still
 * decrypt).
 */
class TinkEncryptor(
    private val aead: Lazy<Aead>,
) : Encryptor {
    override fun encrypt(
        plaintext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray = aead.get().encrypt(plaintext, associatedData)

    override fun decrypt(
        ciphertext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray {
        val primitive = aead.get()
        return try {
            primitive.decrypt(ciphertext, associatedData)
        } catch (e: GeneralSecurityException) {
            throw UndecryptableException(e)
        }
    }
}

/** The ciphertext does not belong to the current key (or was tampered with); it can never be decrypted. */
class UndecryptableException(
    cause: Throwable,
) : GeneralSecurityException("ciphertext cannot be decrypted with the current key", cause)
