package de.vikueb.dlrglernen.data

import de.vikueb.dlrglernen.security.StreamEncryptor
import de.vikueb.dlrglernen.security.UndecryptableStreamException
import java.io.ByteArrayInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Reversible stand-in for the Keystore-backed stream encryptor: XOR with [key], behind a tag byte. */
class FakeStreamEncryptor(
    private val key: Int = 1,
) : StreamEncryptor {
    override fun encrypting(
        ciphertext: OutputStream,
        associatedData: ByteArray,
    ): OutputStream {
        ciphertext.write(tag(associatedData))
        return object : FilterOutputStream(ciphertext) {
            override fun write(b: Int) = out.write(b xor key)
        }
    }

    override fun decrypting(
        ciphertext: InputStream,
        associatedData: ByteArray,
    ): InputStream {
        val bytes =
            try {
                ciphertext.readBytes()
            } catch (e: IOException) {
                throw UndecryptableStreamException(e)
            }
        if (bytes.firstOrNull() != tag(associatedData).toByte()) throw UndecryptableStreamException(IOException("tag mismatch"))
        return ByteArrayInputStream(bytes.drop(1).map { (it.toInt() xor key).toByte() }.toByteArray())
    }

    private fun tag(associatedData: ByteArray) = (associatedData.contentHashCode() * 31 + key) and 0xff
}
