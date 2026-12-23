package de.vikueb.dlrglernen.security

import com.google.crypto.tink.StreamingAead
import dagger.Lazy
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Authenticated encryption of large data as a stream, segment by segment, so it never has to fit into memory.
 * Blocking (the first call may load the key): call it off the main thread. [associatedData] binds a ciphertext to its
 * purpose, as for [Encryptor].
 */
interface StreamEncryptor {
    /** Encrypts what is written to the returned stream into [ciphertext]; closing it finishes the ciphertext. */
    fun encrypting(
        ciphertext: OutputStream,
        associatedData: ByteArray,
    ): OutputStream

    /**
     * The plaintext of [ciphertext]. Reading it throws [UndecryptableStreamException] as soon as the data turns out to
     * be from another key, damaged or cut off; that includes an error reading [ciphertext] itself. A failure to load
     * the key is thrown here, as it is, and says nothing about the data.
     */
    fun decrypting(
        ciphertext: InputStream,
        associatedData: ByteArray,
    ): InputStream
}

/** [StreamEncryptor] backed by a Tink [StreamingAead] (AES-GCM-HKDF), loaded on first use. */
class TinkStreamEncryptor(
    private val streamingAead: Lazy<StreamingAead>,
) : StreamEncryptor {
    override fun encrypting(
        ciphertext: OutputStream,
        associatedData: ByteArray,
    ): OutputStream = streamingAead.get().newEncryptingStream(ciphertext, associatedData)

    override fun decrypting(
        ciphertext: InputStream,
        associatedData: ByteArray,
    ): InputStream {
        val primitive = streamingAead.get()
        // Tink reads the header lazily and reports every failure as an IOException.
        return object : FilterInputStream(primitive.newDecryptingStream(ciphertext, associatedData)) {
            override fun read(): Int = undecryptable { super.read() }

            override fun read(
                b: ByteArray,
                off: Int,
                len: Int,
            ): Int = undecryptable { super.read(b, off, len) }

            override fun skip(n: Long): Long = undecryptable { super.skip(n) }
        }
    }

    private inline fun <T> undecryptable(block: () -> T): T =
        try {
            block()
        } catch (e: IOException) {
            throw UndecryptableStreamException(e)
        }
}

/** A stream that cannot be decrypted with the current key (another key, damaged, cut off or unreadable). */
class UndecryptableStreamException(
    cause: Throwable,
) : IOException("stream cannot be decrypted with the current key", cause)
