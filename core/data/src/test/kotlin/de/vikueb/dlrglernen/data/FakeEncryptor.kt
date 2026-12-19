package de.vikueb.dlrglernen.data

import de.vikueb.dlrglernen.security.Encryptor
import java.security.GeneralSecurityException

/** Reversible stand-in for the Keystore-backed encryptor: XOR with [key], authenticated by a tag byte. */
class FakeEncryptor(
    private val key: Int = 1,
) : Encryptor {
    override fun encrypt(
        plaintext: ByteArray,
        associatedData: ByteArray,
    ) = byteArrayOf(tag(associatedData)) + plaintext.map { (it.toInt() xor key).toByte() }

    override fun decrypt(
        ciphertext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray {
        if (ciphertext.firstOrNull() != tag(associatedData)) throw GeneralSecurityException("decryption failed")
        return ciphertext.drop(1).map { (it.toInt() xor key).toByte() }.toByteArray()
    }

    private fun tag(associatedData: ByteArray) = (associatedData.contentHashCode() * 31 + key).toByte()
}
