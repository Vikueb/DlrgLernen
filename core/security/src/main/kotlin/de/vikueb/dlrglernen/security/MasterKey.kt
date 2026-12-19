package de.vikueb.dlrglernen.security

import com.google.crypto.tink.Aead

/** The key that wraps the app's keyset; in production an AES-256-GCM key in the Android Keystore. */
interface MasterKey {
    fun exists(): Boolean

    /** Creates the key, replacing an existing one. */
    fun generate()

    fun aead(): Aead

    fun delete()
}
