package de.vikueb.dlrglernen.security

import android.content.Context
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplate
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore

/**
 * The app's AES-256-GCM [Aead]: a Tink keyset in private SharedPreferences, wrapped by a master key in the
 * Android Keystore. Kept minimal because the Keystore is unavailable in unit tests (excluded from Kover);
 * everything built on top is tested with an in-memory keyset.
 *
 * If the stored keyset can no longer be unwrapped (e.g. the Keystore key was lost), keyset and master key are
 * recreated. Data encrypted with the old keyset then fails to decrypt, which its owners treat as absent.
 */
internal object KeystoreAead {
    private const val PREF_FILE = "dlrg_keyset"
    private const val KEYSET_NAME = "keyset"
    private const val MASTER_KEY_ALIAS = "dlrg_master_key"

    fun create(context: Context): Aead {
        AeadConfig.register()
        val manager =
            try {
                manager(context)
            } catch (_: GeneralSecurityException) {
                resetAndCreate(context)
            } catch (_: IOException) {
                resetAndCreate(context)
            }
        return manager.keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    private fun resetAndCreate(context: Context): AndroidKeysetManager {
        context.deleteSharedPreferences(PREF_FILE)
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(MASTER_KEY_ALIAS)
        return manager(context)
    }

    private fun manager(context: Context) =
        AndroidKeysetManager
            .Builder()
            .withSharedPref(context, KEYSET_NAME, PREF_FILE)
            .withKeyTemplate(KeyTemplate.createFrom(PredefinedAeadParameters.AES256_GCM))
            .withMasterKeyUri("android-keystore://$MASTER_KEY_ALIAS")
            .build()
}
