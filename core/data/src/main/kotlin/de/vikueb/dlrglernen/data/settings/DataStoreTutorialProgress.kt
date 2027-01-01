package de.vikueb.dlrglernen.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import de.vikueb.dlrglernen.domain.tutorial.TutorialProgress
import de.vikueb.dlrglernen.domain.tutorial.TutorialStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [TutorialProgress] in the app's plain DataStore. An unreadable store fails, so it is not taken for a first start. */
internal class DataStoreTutorialProgress(
    private val dataStore: DataStore<Preferences>,
) : TutorialProgress {
    override val status: Flow<TutorialStatus?> =
        dataStore.data.map { TutorialStatus.fromStored(it[TUTORIAL]) }.distinctUntilChanged()

    override suspend fun setStatus(status: TutorialStatus) {
        dataStore.edit { it[TUTORIAL] = status.name }
    }

    private companion object {
        val TUTORIAL = stringPreferencesKey("tutorial")
    }
}
