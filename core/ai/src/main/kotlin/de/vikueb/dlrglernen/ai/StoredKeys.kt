package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.security.SecretStore

/** [provider]'s key, or null if there is none or the store fails (a run then reports the missing key). */
internal suspend fun SecretStore.keyOrNull(provider: AiProvider): ApiKey? = suspendRunCatching { apiKey(provider) }.getOrNull()
