package de.vikueb.dlrglernen.ui.settings

import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import timber.log.Timber

/**
 * The [de.vikueb.dlrglernen.security.ApiKey.suffix] of the stored key, or null without one; read again when a key is
 * added or removed and on every [reloads] signal (a replaced key keeps `hasApiKey` unchanged). An unreadable key
 * counts as none.
 */
fun SecretStore.keySuffix(reloads: Flow<Unit> = emptyFlow()): Flow<String?> =
    merge(hasApiKey.map {}, reloads)
        .map { apiKey()?.suffix }
        .catch {
            Timber.e(it, "Cannot read the API key")
            emit(null)
        }
