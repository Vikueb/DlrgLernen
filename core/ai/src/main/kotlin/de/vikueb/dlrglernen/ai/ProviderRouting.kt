package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.security.ApiKey
import kotlinx.coroutines.flow.Flow

/** Hands each question to the tutor of its [TutorRequest.selection] provider. */
internal class ProviderCardTutor(
    private val anthropic: CardTutor,
    private val gemini: CardTutor,
) : CardTutor {
    override fun ask(request: TutorRequest): Flow<AiEvent> =
        when (request.selection.provider) {
            AiProvider.ANTHROPIC -> anthropic.ask(request)
            AiProvider.GEMINI -> gemini.ask(request)
        }
}

/** Checks each key with its own provider. */
internal class ProviderKeyVerifier(
    private val anthropic: KeyCheck,
    private val gemini: KeyCheck,
) : ApiKeyVerifier {
    override suspend fun verify(
        provider: AiProvider,
        key: ApiKey,
    ) = when (provider) {
        AiProvider.ANTHROPIC -> anthropic.verify(key)
        AiProvider.GEMINI -> gemini.verify(key)
    }
}
