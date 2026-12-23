package de.vikueb.dlrglernen.security

import android.content.SharedPreferences
import android.security.keystore.KeyPermanentlyInvalidatedException
import com.google.crypto.tink.Aead
import com.google.crypto.tink.Configuration
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.Parameters
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import java.security.GeneralSecurityException
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import java.util.Base64
import javax.crypto.AEADBadTagException

/**
 * A Tink keyset of [parameters] stored in [prefs], encrypted by [masterKey]; by default the app's AES-256-GCM [Aead].
 * It fails closed: the keyset is never stored or read in cleartext. Transient Keystore errors are retried; only a
 * definite loss of the master key (invalidated, unrecoverable, missing or not matching the keyset) resets the keyset,
 * and that is reported to [keyLoss] (if the loss is to be shown). Data encrypted with the old keyset can no longer be
 * decrypted then. Each keyset needs its own [masterKey]: a reset deletes it.
 */
class KeysetAead(
    private val masterKey: MasterKey,
    private val prefs: SharedPreferences,
    private val keyLoss: KeyLossSignal?,
    private val parameters: Parameters = PredefinedAeadParameters.AES256_GCM,
    private val backoff: (millis: Long) -> Unit = Thread::sleep,
) {
    /** Blocking (Keystore and disk access): call it off the main thread. */
    fun load(): Aead = load(Aead::class.java)

    /** The keyset's [primitive] (matching its [parameters]); blocking like [load]. */
    fun <P : Any> load(primitive: Class<P>): P {
        AeadConfig.register()
        StreamingAeadConfig.register()
        return retryingTransientErrors {
            (readKeyset() ?: createKeyset()).getPrimitive(configuration, primitive)
        }
    }

    private fun readKeyset(): KeysetHandle? {
        val stored = prefs.getString(KEYSET, null) ?: return null
        if (!masterKey.exists()) return reset()
        return try {
            TinkProtoKeysetFormat.parseEncryptedKeyset(Base64.getDecoder().decode(stored), masterKey.aead(), ASSOCIATED_DATA, configuration)
        } catch (e: GeneralSecurityException) {
            if (e.isKeyLoss()) reset() else throw e
        }
    }

    private fun createKeyset(): KeysetHandle {
        if (!masterKey.exists()) masterKey.generate()
        val keyset = KeysetHandle.generateNew(parameters, configuration)
        val encrypted = TinkProtoKeysetFormat.serializeEncryptedKeyset(keyset, masterKey.aead(), ASSOCIATED_DATA, configuration)
        prefs.commitOrThrow { putString(KEYSET, Base64.getEncoder().encodeToString(encrypted)) }
        return keyset
    }

    private fun reset(): KeysetHandle? {
        keyLoss?.report(KeyLoss.KEYSET)
        prefs.commitOrThrow { remove(KEYSET) }
        masterKey.delete()
        return null
    }

    private fun <T> retryingTransientErrors(block: () -> T): T {
        repeat(RETRIES) { attempt ->
            try {
                return block()
            } catch (e: ProviderException) {
                backoff(BACKOFF_MILLIS * (attempt + 1))
            } catch (e: KeyStoreException) {
                backoff(BACKOFF_MILLIS * (attempt + 1))
            }
        }
        return block()
    }

    private fun Throwable.isKeyLoss(): Boolean =
        generateSequence(this) { it.cause }.any {
            it is KeyPermanentlyInvalidatedException || it is UnrecoverableKeyException || it is AEADBadTagException
        }

    private companion object {
        const val KEYSET = "keyset"
        const val RETRIES = 2
        const val BACKOFF_MILLIS = 50L
        val ASSOCIATED_DATA = "dlrg_keyset/v1".encodeToByteArray()
        val configuration: Configuration = RegistryConfiguration.get()
    }
}
