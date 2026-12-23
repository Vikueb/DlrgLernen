package de.vikueb.dlrglernen.ai

import com.anthropic.models.models.ModelListParams
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.security.ApiKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible

/** Checks an API key before it is stored. */
fun interface ApiKeyVerifier {
    /** Null if [provider] accepts [key], else why not (e.g. [AiError.Unauthorized] or [AiError.Offline]). */
    suspend fun verify(
        provider: AiProvider,
        key: ApiKey,
    ): AiError?
}

/** One provider's key check; [ProviderKeyVerifier] picks it. */
internal fun interface KeyCheck {
    suspend fun verify(key: ApiKey): AiError?
}

/**
 * Verifies an Anthropic key by listing one model (`GET /v1/models?limit=1`): authenticated, but free of tokens. It
 * does not detect missing credit, which only shows on a message request.
 */
internal class AnthropicKeyVerifier(
    private val clients: AnthropicClients,
    private val ioDispatcher: CoroutineDispatcher,
) : KeyCheck {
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

/**
 * Verifies a Gemini key by listing one model (`GET /v1beta/models?pageSize=1`, key in the header): free of tokens. It
 * does not detect a missing billing account, which only shows on a request to a paid-only model.
 */
internal class GeminiKeyVerifier(
    private val http: GeminiHttp,
    private val ioDispatcher: CoroutineDispatcher,
) : KeyCheck {
    override suspend fun verify(key: ApiKey): AiError? = http.listOneModel(key).checkKey(ioDispatcher) { it.geminiError() }
}

/**
 * Verifies an OpenAI key by listing the models (`GET /v1/models`, key in the `Authorization` header; the list is not
 * read): free of tokens. It does not detect missing credit, which only shows on a request (429 `insufficient_quota`).
 * A key restricted to some endpoints may lack "Models: Read" and get a 403 here though it can answer questions:
 * [AiError.CheckNotAllowed]. Only a 403 for an unsupported country stays [AiError.Forbidden].
 */
internal class OpenAiKeyVerifier(
    private val http: OpenAiHttp,
    private val ioDispatcher: CoroutineDispatcher,
) : KeyCheck {
    override suspend fun verify(key: ApiKey): AiError? =
        http.listModels(key).checkKey(ioDispatcher) { it.openAiError(keyCheck = true) }
}
