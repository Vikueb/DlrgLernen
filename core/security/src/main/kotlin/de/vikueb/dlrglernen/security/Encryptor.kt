package de.vikueb.dlrglernen.security

import com.google.crypto.tink.Aead

/**
 * Authenticated encryption for small secrets. [associatedData] is authenticated but not encrypted: it binds a
 * ciphertext to its purpose (e.g. the entry name), so a ciphertext cannot be moved to another entry.
 */
interface Encryptor {
    fun encrypt(
        plaintext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray

    /** @throws java.security.GeneralSecurityException if [ciphertext] was not made with this key and [associatedData]. */
    fun decrypt(
        ciphertext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray
}

/** [Encryptor] backed by a Tink [Aead]; the Tink keyset handles key rotation (old keys still decrypt). */
class TinkEncryptor(
    private val aead: Aead,
) : Encryptor {
    override fun encrypt(
        plaintext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray = aead.encrypt(plaintext, associatedData)

    override fun decrypt(
        ciphertext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray = aead.decrypt(ciphertext, associatedData)
}
