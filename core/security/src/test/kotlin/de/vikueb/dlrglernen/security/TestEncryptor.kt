package de.vikueb.dlrglernen.security

import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters

/** A fresh AES256-GCM key in memory: the Android Keystore is not available in unit tests. */
fun inMemoryAead(): Aead {
    AeadConfig.register()
    val configuration = RegistryConfiguration.get()
    return KeysetHandle.generateNew(PredefinedAeadParameters.AES256_GCM, configuration).getPrimitive(configuration, Aead::class.java)
}

fun testEncryptor(): TinkEncryptor {
    val aead = inMemoryAead()
    return TinkEncryptor { aead }
}
