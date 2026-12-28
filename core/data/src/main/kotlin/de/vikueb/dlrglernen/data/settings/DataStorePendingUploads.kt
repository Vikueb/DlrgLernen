package de.vikueb.dlrglernen.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.time.Instant

/**
 * [PendingUploads] in the plain AI settings store as `id@epochSeconds` entries, one set per provider: file ids are no
 * secret. Anthropic keeps the set from before the provider choice existed, so its ids survive an update.
 */
internal class DataStorePendingUploads(
    private val dataStore: DataStore<Preferences>,
) : PendingUploads {
    override suspend fun all(provider: AiProvider): Map<String, Instant?> =
        dataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .first()[provider.ids]
            .orEmpty()
            .associate { entry -> entry.substringBefore(SEPARATOR) to entry.uploadTime() }

    override suspend fun add(
        provider: AiProvider,
        id: String,
        uploadedAt: Instant,
    ) {
        dataStore.edit { it[provider.ids] = it[provider.ids].orEmpty() + "$id$SEPARATOR${uploadedAt.epochSecond}" }
    }

    override suspend fun remove(
        provider: AiProvider,
        id: String,
    ) {
        dataStore.edit { preferences ->
            preferences[provider.ids] =
                preferences[provider.ids].orEmpty().filterNot { it.substringBefore(SEPARATOR) == id }.toSet()
        }
    }

    /** Entries from before the time was stored have none. */
    private fun String.uploadTime(): Instant? = substringAfter(SEPARATOR, "").toLongOrNull()?.let(Instant::ofEpochSecond)

    private companion object {
        val ANTHROPIC_IDS = stringSetPreferencesKey("pending_upload_ids")
        val GEMINI_IDS = stringSetPreferencesKey("pending_upload_ids_gemini")
        val OPENAI_IDS = stringSetPreferencesKey("pending_upload_ids_openai")

        // The on-device model uploads nothing; its entry stays empty.
        val ON_DEVICE_IDS = stringSetPreferencesKey("pending_upload_ids_on_device")

        val AiProvider.ids: Preferences.Key<Set<String>>
            get() =
                when (this) {
                    AiProvider.ANTHROPIC -> ANTHROPIC_IDS
                    AiProvider.GEMINI -> GEMINI_IDS
                    AiProvider.OPENAI -> OPENAI_IDS
                    AiProvider.ON_DEVICE -> ON_DEVICE_IDS
                }

        /** Not part of Anthropic file ids (letters, digits, underscores) nor Gemini's (`files/` + `[a-z0-9-]`). */
        const val SEPARATOR = '@'
    }
}
