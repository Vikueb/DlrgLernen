package de.vikueb.dlrglernen.security

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.GeneralSecurityException

class TinkEncryptorTest {
    private val encryptor = testEncryptor()
    private val plaintext = "secret".toByteArray()
    private val associatedData = "entry".toByteArray()

    @Test
    fun `decrypts what it encrypted`() {
        val ciphertext = encryptor.encrypt(plaintext, associatedData)

        assertThat(encryptor.decrypt(ciphertext, associatedData)).isEqualTo(plaintext)
    }

    @Test
    fun `ciphertext hides the plaintext and is randomized`() {
        val first = encryptor.encrypt(plaintext, associatedData)
        val second = encryptor.encrypt(plaintext, associatedData)

        assertThat(String(first, Charsets.ISO_8859_1)).doesNotContain("secret")
        assertThat(first).isNotEqualTo(second)
    }

    @Test
    fun `rejects other associated data`() {
        val ciphertext = encryptor.encrypt(plaintext, associatedData)

        assertThrows(GeneralSecurityException::class.java) { encryptor.decrypt(ciphertext, "other".toByteArray()) }
    }

    @Test
    fun `rejects tampered ciphertext`() {
        val ciphertext = encryptor.encrypt(plaintext, associatedData)
        ciphertext[ciphertext.lastIndex] = (ciphertext.last() + 1).toByte()

        assertThrows(GeneralSecurityException::class.java) { encryptor.decrypt(ciphertext, associatedData) }
    }

    @Test
    fun `rejects ciphertext of another key`() {
        val ciphertext = testEncryptor().encrypt(plaintext, associatedData)

        assertThrows(GeneralSecurityException::class.java) { encryptor.decrypt(ciphertext, associatedData) }
    }
}
