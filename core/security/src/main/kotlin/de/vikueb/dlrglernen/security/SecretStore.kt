package de.vikueb.dlrglernen.security

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import de.vikueb.dlrglernen.domain.ai.AiProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

/** Stores the user's API keys, one per provider that [AiProvider.usesKey], encrypted at rest. */
interface SecretStore {
    fun hasApiKey(provider: AiProvider): Flow<Boolean>

    /**
     * The key stored for [provider], or null if there is none, it can no longer be decrypted or it does not fit the
     * provider's format (it is removed then).
     */
    suspend fun apiKey(provider: AiProvider): ApiKey?

    suspend fun saveApiKey(
        provider: AiProvider,
        key: ApiKey,
    )

    suspend fun clearApiKey(provider: AiProvider)
}

/**
 * [SecretStore] keeping only [encryptor] ciphertext in [dataStore], one entry per provider; the entry name is the
 * associated data, so a ciphertext copied to another entry does not decrypt. Anthropic keeps the entry name from
 * before there were providers. Encryption (which may first load the Keystore key) runs on [ioDispatcher].
 */
class DataStoreSecretStore(
    private val dataStore: DataStore<Preferences>,
    private val encryptor: Encryptor,
    private val ioDispatcher: CoroutineDispatcher,
) : SecretStore {
    override fun hasApiKey(provider: AiProvider): Flow<Boolean> {
        val entry = provider.entry ?: return flowOf(false)
        return dataStore.data.map { entry in it }.distinctUntilChanged()
    }

    override suspend fun apiKey(provider: AiProvider): ApiKey? {
        val entry = provider.entry ?: return null
        val ciphertext = dataStore.data.first()[entry] ?: return null
        val key = withContext(ioDispatcher) { decrypt(ciphertext, entry) }?.let { ApiKey.parse(it, provider) }
        if (key == null) dataStore.edit { if (it[entry].contentEquals(ciphertext)) it.remove(entry) }
        return key
    }

    override suspend fun saveApiKey(
        provider: AiProvider,
        key: ApiKey,
    ) {
        val entry = requireNotNull(provider.entry) { "$provider takes no key" }
        val ciphertext = withContext(ioDispatcher) { encryptor.encrypt(key.value.encodeToByteArray(), entry.associatedData) }
        dataStore.edit { it[entry] = ciphertext }
    }

    override suspend fun clearApiKey(provider: AiProvider) {
        val entry = provider.entry ?: return
        dataStore.edit { it.remove(entry) }
    }

    private fun decrypt(
        ciphertext: ByteArray,
        entry: Preferences.Key<ByteArray>,
    ): String? =
        try {
            encryptor.decrypt(ciphertext, entry.associatedData).decodeToString()
        } catch (_: UndecryptableException) {
            null
        }

    companion object {
        /** The entry of the provider's key; null for a provider without one. */
        private val AiProvider.entry
            get() =
                when (this) {
                    AiProvider.ANTHROPIC -> byteArrayPreferencesKey("api_key")
                    AiProvider.GEMINI -> byteArrayPreferencesKey("api_key_gemini")
                    AiProvider.OPENAI -> byteArrayPreferencesKey("api_key_openai")
                    AiProvider.ON_DEVICE -> null
                }

        private val Preferences.Key<ByteArray>.associatedData get() = name.encodeToByteArray()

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
