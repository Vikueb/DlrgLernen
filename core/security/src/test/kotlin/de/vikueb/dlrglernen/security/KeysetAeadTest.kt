package de.vikueb.dlrglernen.security

import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.TinkProtoKeysetFormat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.security.GeneralSecurityException
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import java.util.Base64
import javax.crypto.AEADBadTagException

@RunWith(RobolectricTestRunner::class)
class KeysetAeadTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("keyset", Context.MODE_PRIVATE)
    private val masterKey = FakeMasterKey()
    private val keyLoss = FakeKeyLossSignal()
    private val backoffs = mutableListOf<Long>()
    private val plaintext = "secret".toByteArray()
    private val associatedData = "entry".toByteArray()

    private fun load() = KeysetAead(masterKey, prefs, keyLoss) { backoffs += it }.load()

    @Test
    fun reusesTheStoredKeyset() {
        val ciphertext = load().encrypt(plaintext, associatedData)

        assertThat(load().decrypt(ciphertext, associatedData)).isEqualTo(plaintext)
        assertThat(keyLoss.losses.value).isEmpty()
    }

    @Test
    fun storesTheKeysetOnlyEncryptedByTheMasterKey() {
        load()
        val stored = Base64.getDecoder().decode(prefs.all.values.single() as String)

        assertThat(
            runCatching {
                TinkProtoKeysetFormat.parseKeyset(stored, InsecureSecretKeyAccess.get(), RegistryConfiguration.get())
            }.isFailure,
        ).isTrue()
    }

    @Test
    fun retriesTransientKeystoreErrors() {
        load()
        masterKey.failures += listOf(ProviderException("busy"), KeyStoreException("busy"))

        load()

        assertThat(backoffs).hasSize(2)
        assertThat(keyLoss.losses.value).isEmpty()
    }

    @Test
    fun failsClosedWhenTransientErrorsPersist() {
        val ciphertext = load().encrypt(plaintext, associatedData)
        repeat(3) { masterKey.failures += ProviderException("busy") }

        assertThat(runCatching { load() }.exceptionOrNull()).isInstanceOf(ProviderException::class.java)
        assertThat(load().decrypt(ciphertext, associatedData)).isEqualTo(plaintext)
    }

    @Test
    fun failsClosedOnOtherErrorsWithoutResetting() {
        val ciphertext = load().encrypt(plaintext, associatedData)
        masterKey.failures += GeneralSecurityException("unexpected")

        assertThat(runCatching { load() }.isFailure).isTrue()
        assertThat(keyLoss.losses.value).isEmpty()
        assertThat(load().decrypt(ciphertext, associatedData)).isEqualTo(plaintext)
    }

    @Test
    fun resetsAndSignalsOnDefiniteKeyLoss() {
        val losses: List<() -> Unit> =
            listOf(
                { masterKey.failures += KeyPermanentlyInvalidatedException() },
                { masterKey.failures += UnrecoverableKeyException() },
                { masterKey.failures += GeneralSecurityException(AEADBadTagException()) },
                { masterKey.delete() },
                {
                    masterKey.delete()
                    masterKey.generate()
                },
            )
        losses.forEach { loseKey ->
            val ciphertext = load().encrypt(plaintext, associatedData)
            keyLoss.acknowledge()
            loseKey()

            val aead = load()

            assertThat(keyLoss.losses.value).containsExactly(KeyLoss.KEYSET)
            assertThat(runCatching { aead.decrypt(ciphertext, associatedData) }.isFailure).isTrue()
            assertThat(load().decrypt(aead.encrypt(plaintext, associatedData), associatedData)).isEqualTo(plaintext)
        }
    }
}
