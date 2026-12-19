package de.vikueb.dlrglernen.security

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.KeyStoreException

class TinkEncryptorTest {
    private val encryptor = testEncryptor()
    private val plaintext = "secret".toByteArray()
    private val associatedData = "entry".toByteArray()

    @Test
    fun decryptsWhatItEncrypted() {
        val ciphertext = encryptor.encrypt(plaintext, associatedData)

        assertThat(encryptor.decrypt(ciphertext, associatedData)).isEqualTo(plaintext)
    }

    @Test
    fun ciphertextHidesThePlaintextAndIsRandomized() {
        val first = encryptor.encrypt(plaintext, associatedData)
        val second = encryptor.encrypt(plaintext, associatedData)

        assertThat(String(first, Charsets.ISO_8859_1)).doesNotContain("secret")
        assertThat(first).isNotEqualTo(second)
    }

    @Test
    fun rejectsOtherAssociatedData() {
        val ciphertext = encryptor.encrypt(plaintext, associatedData)

        assertThrows(UndecryptableException::class.java) { encryptor.decrypt(ciphertext, "other".toByteArray()) }
    }

    @Test
    fun rejectsTamperedCiphertext() {
        val ciphertext = encryptor.encrypt(plaintext, associatedData)
        ciphertext[ciphertext.lastIndex] = (ciphertext.last() + 1).toByte()

        assertThrows(UndecryptableException::class.java) { encryptor.decrypt(ciphertext, associatedData) }
    }

    @Test
    fun rejectsCiphertextOfAnotherKey() {
        val ciphertext = testEncryptor().encrypt(plaintext, associatedData)

        assertThrows(UndecryptableException::class.java) { encryptor.decrypt(ciphertext, associatedData) }
    }

    @Test
    fun passesKeyLoadingFailuresThroughUnwrapped() {
        val failing = TinkEncryptor { throw KeyStoreException("keystore busy") }

        assertThrows(KeyStoreException::class.java) { failing.decrypt(byteArrayOf(1), associatedData) }
    }
}
