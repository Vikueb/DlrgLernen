package de.vikueb.dlrglernen.security

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.security.GeneralSecurityException

/** Stores the user's API key encrypted at rest. */
interface SecretStore {
    val hasApiKey: Flow<Boolean>

    /** The stored key, or null if there is none or it can no longer be decrypted (it is removed then). */
    suspend fun apiKey(): ApiKey?

    suspend fun saveApiKey(key: ApiKey)

    suspend fun clearApiKey()
}

/**
 * [SecretStore] keeping only [encryptor] ciphertext in [dataStore]; the entry name is the associated data.
 * Encryption (which may first load the Keystore key) runs on [ioDispatcher].
 */
class DataStoreSecretStore(
    private val dataStore: DataStore<Preferences>,
    private val encryptor: Encryptor,
    private val ioDispatcher: CoroutineDispatcher,
) : SecretStore {
    override val hasApiKey: Flow<Boolean> = dataStore.data.map { API_KEY in it }.distinctUntilChanged()

    override suspend fun apiKey(): ApiKey? {
        val ciphertext = dataStore.data.first()[API_KEY] ?: return null
        val key = withContext(ioDispatcher) { decrypt(ciphertext) }?.let(ApiKey::parse)
        if (key == null) dataStore.edit { if (it[API_KEY].contentEquals(ciphertext)) it.remove(API_KEY) }
        return key
    }

    override suspend fun saveApiKey(key: ApiKey) {
        val ciphertext = withContext(ioDispatcher) { encryptor.encrypt(key.value.encodeToByteArray(), ASSOCIATED_DATA) }
        dataStore.edit { it[API_KEY] = ciphertext }
    }

    override suspend fun clearApiKey() {
        dataStore.edit { it.remove(API_KEY) }
    }

    private fun decrypt(ciphertext: ByteArray): String? =
        try {
            encryptor.decrypt(ciphertext, ASSOCIATED_DATA).decodeToString()
        } catch (_: GeneralSecurityException) {
            null
        }

    companion object {
        private val API_KEY = byteArrayPreferencesKey("api_key")
        private val ASSOCIATED_DATA = API_KEY.name.encodeToByteArray()

        /** The DataStore for secrets; a corrupt file is replaced by an empty one (the secret is then absent). */
        fun preferences(
            scope: CoroutineScope,
            file: () -> File,
        ): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                scope = scope,
                produceFile = file,
            )
    }
}
