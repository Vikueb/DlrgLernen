package de.vikueb.dlrglernen.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class TinkStreamEncryptorTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("stream", Context.MODE_PRIVATE)
    private val masterKey = FakeMasterKey()
    private val streamingAead =
        KeysetAead(masterKey, prefs, keyLoss = null, PredefinedStreamingAeadParameters.AES256_GCM_HKDF_1MB)
            .load(StreamingAead::class.java)
    private val encryptor = TinkStreamEncryptor { streamingAead }
    private val associatedData = "document".toByteArray()

    // Several 1 MB segments, so the stream is really processed piece by piece.
    private val plaintext = Random(7).nextBytes(2_500_000)

    private fun encrypt(bytes: ByteArray = plaintext): ByteArray =
        ByteArrayOutputStream().also { out -> encryptor.encrypting(out, associatedData).use { it.write(bytes) } }.toByteArray()

    private fun decrypt(
        ciphertext: ByteArray,
        with: StreamEncryptor = encryptor,
        data: ByteArray = associatedData,
    ): ByteArray = with.decrypting(ByteArrayInputStream(ciphertext), data).use { it.readBytes() }

    @Test
    fun decryptsWhatItEncryptedAndHidesIt() {
        val ciphertext = encrypt()

        assertThat(decrypt(ciphertext)).isEqualTo(plaintext)
        assertThat(ciphertext.asList().windowed(64, 64).take(4)).doesNotContain(plaintext.asList().take(64))
    }

    @Test
    fun theKeysetIsStoredAndReused() {
        val ciphertext = encrypt()
        val reloaded =
            KeysetAead(masterKey, prefs, keyLoss = null, PredefinedStreamingAeadParameters.AES256_GCM_HKDF_1MB)
                .load(StreamingAead::class.java)

        assertThat(decrypt(ciphertext, TinkStreamEncryptor { reloaded })).isEqualTo(plaintext)
    }

    @Test
    fun rejectsOtherAssociatedDataTamperingTruncationAndOtherKeys() {
        val ciphertext = encrypt()
        val tampered = ciphertext.copyOf().also { it[1_500_000] = (it[1_500_000] + 1).toByte() }
        val otherKey =
            KeysetAead(
                FakeMasterKey(),
                prefs.also { it.edit().clear().commit() },
                null,
                PredefinedStreamingAeadParameters.AES256_GCM_HKDF_1MB,
            ).load(StreamingAead::class.java)

        assertThrows(UndecryptableStreamException::class.java) { decrypt(ciphertext, data = "other".toByteArray()) }
        assertThrows(UndecryptableStreamException::class.java) { decrypt(tampered) }
        assertThrows(UndecryptableStreamException::class.java) { decrypt(ciphertext.copyOf(1_200_000)) }
        assertThrows(UndecryptableStreamException::class.java) { decrypt(ciphertext, TinkStreamEncryptor { otherKey }) }
    }

    @Test
    fun aLostMasterKeyResetsTheKeysetWithoutASignal() {
        val ciphertext = encrypt()
        masterKey.delete()

        val reset =
            KeysetAead(masterKey, prefs, keyLoss = null, PredefinedStreamingAeadParameters.AES256_GCM_HKDF_1MB)
                .load(StreamingAead::class.java)

        assertThrows(UndecryptableStreamException::class.java) { decrypt(ciphertext, TinkStreamEncryptor { reset }) }
    }
}
