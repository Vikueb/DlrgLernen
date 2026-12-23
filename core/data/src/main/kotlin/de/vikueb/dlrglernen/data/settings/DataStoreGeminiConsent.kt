package de.vikueb.dlrglernen.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import de.vikueb.dlrglernen.domain.ai.GeminiConsent
import de.vikueb.dlrglernen.domain.ai.GeminiTerms
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.Clock
import java.time.Instant

/**
 * [GeminiConsent] in the AI settings' DataStore: the confirmed terms version and when it was confirmed. A stored
 * version other than [termsVersion] counts as not confirmed, so new terms are asked again.
 */
internal class DataStoreGeminiConsent(
    private val dataStore: DataStore<Preferences>,
    private val clock: Clock = Clock.systemUTC(),
    private val termsVersion: String = GeminiTerms.VERSION,
) : GeminiConsent {
    private val current = dataStore.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }.map { it.takeIfCurrent() }

    override val confirmed: Flow<Boolean> = current.map { it != null }.distinctUntilChanged()

    override val confirmedAt: Flow<Instant?> = current.map { it?.get(CONFIRMED_AT)?.let(Instant::ofEpochMilli) }.distinctUntilChanged()

    override suspend fun confirm() {
        dataStore.edit {
            it[VERSION] = termsVersion
            it[CONFIRMED_AT] = clock.millis()
        }
    }

    override suspend fun clear() {
        dataStore.edit {
            it.remove(VERSION)
            it.remove(CONFIRMED_AT)
        }
    }

    private fun Preferences.takeIfCurrent(): Preferences? = takeIf { it[VERSION] == termsVersion }

    private companion object {
        val VERSION = stringPreferencesKey("gemini_terms_version")
        val CONFIRMED_AT = longPreferencesKey("gemini_terms_confirmed_at")
    }
}
