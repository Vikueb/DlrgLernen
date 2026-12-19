package de.vikueb.dlrglernen.security

import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters

/** A [TinkEncryptor] with a fresh in-memory keyset: the Android Keystore is not available in unit tests. */
fun testEncryptor(): TinkEncryptor {
    AeadConfig.register()
    val configuration = RegistryConfiguration.get()
    val aead = KeysetHandle.generateNew(PredefinedAeadParameters.AES256_GCM, configuration).getPrimitive(configuration, Aead::class.java)
    return TinkEncryptor(aead)
}
