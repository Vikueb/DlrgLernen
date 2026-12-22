package de.vikueb.dlrglernen.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import de.vikueb.dlrglernen.domain.settings.AppearanceSettings
import de.vikueb.dlrglernen.domain.settings.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

/** [AppearanceSettings] in a plain (unencrypted) DataStore: the design is no secret. */
internal class DataStoreAppearanceSettings(
    private val dataStore: DataStore<Preferences>,
) : AppearanceSettings {
    override val themeMode: Flow<ThemeMode> =
        dataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .map { ThemeMode.fromStored(it[THEME]) }
            .distinctUntilChanged()

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME] = mode.name }
    }

    private companion object {
        val THEME = stringPreferencesKey("theme")
    }
}
