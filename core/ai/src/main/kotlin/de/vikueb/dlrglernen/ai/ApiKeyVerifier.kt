package de.vikueb.dlrglernen.ai

import com.anthropic.models.models.ModelListParams
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.security.ApiKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible

/** Checks an API key before it is stored. */
fun interface ApiKeyVerifier {
    /** Null if Anthropic accepts [key], else why not (e.g. [AiError.Unauthorized] or [AiError.Offline]). */
    suspend fun verify(key: ApiKey): AiError?
}

/**
 * Verifies a key by listing one model (`GET /v1/models?limit=1`): authenticated, but free of tokens. It does not
 * detect missing credit, which only shows on a message request.
 */
internal class AnthropicKeyVerifier(
    private val clients: AnthropicClients,
    private val ioDispatcher: CoroutineDispatcher,
) : ApiKeyVerifier {
    override suspend fun verify(key: ApiKey): AiError? =
        runInterruptible(ioDispatcher) {
            val client = clients.create(key)
            try {
                client.models().list(ModelListParams.builder().limit(1).build())
                null
            } catch (e: RuntimeException) {
                // The SDK reports network errors, HTTP errors and invalid responses as unchecked exceptions.
                e.toAiError()
            } finally {
                client.close()
            }
        }
}
