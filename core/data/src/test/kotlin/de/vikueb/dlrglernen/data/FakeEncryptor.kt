package de.vikueb.dlrglernen.data

import de.vikueb.dlrglernen.security.Encryptor
import de.vikueb.dlrglernen.security.UndecryptableException
import java.security.GeneralSecurityException

/** Reversible stand-in for the Keystore-backed encryptor: XOR with [key], authenticated by a tag byte. */
class FakeEncryptor(
    private val key: Int = 1,
) : Encryptor {
    /** Thrown by every call, e.g. to simulate a Keystore that is temporarily unavailable. */
    var failure: Exception? = null

    override fun encrypt(
        plaintext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray {
        failure?.let { throw it }
        return byteArrayOf(tag(associatedData)) + plaintext.map { (it.toInt() xor key).toByte() }
    }

    override fun decrypt(
        ciphertext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray {
        failure?.let { throw it }
        if (ciphertext.firstOrNull() != tag(associatedData)) throw UndecryptableException(GeneralSecurityException("tag mismatch"))
        return ciphertext.drop(1).map { (it.toInt() xor key).toByte() }.toByteArray()
    }

    private fun tag(associatedData: ByteArray) = (associatedData.contentHashCode() * 31 + key).toByte()
}
