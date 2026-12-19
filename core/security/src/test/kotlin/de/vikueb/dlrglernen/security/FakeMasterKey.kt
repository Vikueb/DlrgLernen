package de.vikueb.dlrglernen.security

import com.google.crypto.tink.Aead
import java.security.GeneralSecurityException
import javax.crypto.AEADBadTagException

/**
 * In-memory stand-in for the Android Keystore key; [failures] are thrown by the next [aead] calls. Like the
 * Keystore, it reports ciphertext of another key as [AEADBadTagException].
 */
class FakeMasterKey : MasterKey {
    private var key: Aead? = null
    val failures = ArrayDeque<Exception>()

    override fun exists() = key != null

    override fun generate() {
        key = inMemoryAead()
    }

    override fun aead(): Aead {
        failures.removeFirstOrNull()?.let { throw it }
        val aead = checkNotNull(key) { "no master key" }
        return object : Aead by aead {
            override fun decrypt(
                ciphertext: ByteArray,
                associatedData: ByteArray,
            ): ByteArray =
                try {
                    aead.decrypt(ciphertext, associatedData)
                } catch (_: GeneralSecurityException) {
                    throw AEADBadTagException()
                }
        }
    }

    override fun delete() {
        key = null
    }
}
