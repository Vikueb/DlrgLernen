package de.vikueb.dlrglernen.ui.settings

import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import timber.log.Timber

/**
 * The [de.vikueb.dlrglernen.security.ApiKey.suffix] of [provider]'s stored key, or null without one; read again when
 * a key is added or removed and on every [reloads] signal (a replaced key keeps `hasApiKey` unchanged). An unreadable
 * key counts as none.
 */
fun SecretStore.keySuffix(
    provider: AiProvider,
    reloads: Flow<Unit> = emptyFlow(),
): Flow<String?> =
    merge(hasApiKey(provider).map {}, reloads)
        .map { apiKey(provider)?.suffix }
        .catch {
            Timber.e(it, "Cannot read the API key")
            emit(null)
        }
