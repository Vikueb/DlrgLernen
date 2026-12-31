package de.vikueb.dlrglernen.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.domain.settings.AnswerSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [AnswerSettings] in the app's plain DataStore. An unreadable store fails, so it is not taken for "never asked". */
internal class DataStoreAnswerSettings(
    private val dataStore: DataStore<Preferences>,
) : AnswerSettings {
    override val answerInput: Flow<AnswerInput?> =
        dataStore.data.map { AnswerInput.fromStored(it[ANSWER_INPUT]) }.distinctUntilChanged()

    override suspend fun setAnswerInput(input: AnswerInput) {
        dataStore.edit { it[ANSWER_INPUT] = input.name }
    }

    private companion object {
        val ANSWER_INPUT = stringPreferencesKey("answer_input")
    }
}
