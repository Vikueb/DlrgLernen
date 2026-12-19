package de.vikueb.dlrglernen.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.TinkProtoKeysetFormat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Base64

/** [KeysetAead] with the real Android Keystore. */
@RunWith(AndroidJUnit4::class)
class KeystoreKeysetAeadTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val masterKey = AndroidKeystoreMasterKey("dlrg_test_master_key")
    private val prefs = context.getSharedPreferences("dlrg_test_keyset", Context.MODE_PRIVATE)
    private val keyLoss = PreferencesKeyLossSignal(context.getSharedPreferences("dlrg_test_key_loss", Context.MODE_PRIVATE))
    private val plaintext = "secret".toByteArray()
    private val associatedData = "entry".toByteArray()

    private fun load() = KeysetAead(masterKey, prefs, keyLoss).load()

    @After
    fun cleanUp() {
        masterKey.delete()
        prefs.edit().clear().commit()
        keyLoss.acknowledge()
    }

    @Test
    fun roundTripsAndReopensWithANewInstance() {
        val ciphertext = load().encrypt(plaintext, associatedData)

        assertThat(load().decrypt(ciphertext, associatedData)).isEqualTo(plaintext)
        assertThat(keyLoss.losses.value).isEmpty()
    }

    @Test
    fun storesNoCleartextKeyset() {
        load()
        val stored = Base64.getDecoder().decode(prefs.all.values.single() as String)

        val parsed = runCatching { TinkProtoKeysetFormat.parseKeyset(stored, InsecureSecretKeyAccess.get(), RegistryConfiguration.get()) }

        assertThat(parsed.isFailure).isTrue()
    }

    @Test
    fun failsClosedAndSignalsWhenTheMasterKeyIsDeleted() {
        val ciphertext = load().encrypt(plaintext, associatedData)
        masterKey.delete()

        val aead = load()

        assertThat(keyLoss.losses.value).containsExactly(KeyLoss.KEYSET)
        assertThat(runCatching { aead.decrypt(ciphertext, associatedData) }.isFailure).isTrue()
    }
}
