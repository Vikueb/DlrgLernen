package de.vikueb.dlrglernen.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.google.crypto.tink.Aead
import com.google.crypto.tink.integration.android.AndroidKeystore
import java.security.ProviderException

/**
 * [MasterKey] in the Android Keystore, StrongBox-backed where available. Kept minimal because the Keystore does not
 * exist in unit tests (excluded from Kover); it is covered by an instrumented test.
 */
internal class AndroidKeystoreMasterKey(
    private val alias: String,
) : MasterKey {
    override fun exists() = AndroidKeystore.hasKey(alias)

    override fun generate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                return AndroidKeystore.generateNewKeyWithSpec(spec().setIsStrongBoxBacked(true).build())
            } catch (_: ProviderException) {
                // Includes StrongBoxUnavailableException: fall back to the TEE.
            }
        }
        AndroidKeystore.generateNewKeyWithSpec(spec().build())
    }

    override fun aead(): Aead = AndroidKeystore.getAead(alias)

    override fun delete() = AndroidKeystore.deleteKey(alias)

    private fun spec() =
        KeyGenParameterSpec
            .Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(KEY_BITS)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)

    private companion object {
        const val KEY_BITS = 256
    }
}
