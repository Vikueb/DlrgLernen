package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.generation.DeckGenerator
import de.vikueb.dlrglernen.domain.generation.GenerationEvent
import de.vikueb.dlrglernen.domain.generation.GenerationRequest
import de.vikueb.dlrglernen.domain.generation.UploadCleaner
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.ApiKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Hands each question to the tutor of its [TutorRequest.selection] provider. */
internal class ProviderCardTutor(
    private val anthropic: CardTutor,
    private val gemini: CardTutor,
    private val openAi: CardTutor,
    private val onDevice: CardTutor,
) : CardTutor {
    override fun ask(request: TutorRequest): Flow<AiEvent> =
        when (request.selection.provider) {
            AiProvider.ANTHROPIC -> anthropic.ask(request)
            AiProvider.GEMINI -> gemini.ask(request)
            AiProvider.OPENAI -> openAi.ask(request)
            AiProvider.ON_DEVICE -> onDevice.ask(request)
        }
}

/**
 * Hands each generation run to the generator of its [GenerationRequest.selection] provider. The on-device model cannot
 * generate decks ([AiProvider.capabilities]); the UI does not offer it, and a run that gets here fails at once.
 */
internal class ProviderDeckGenerator(
    private val anthropic: DeckGenerator,
    private val gemini: DeckGenerator,
    private val openAi: DeckGenerator,
) : DeckGenerator {
    override fun generate(request: GenerationRequest): Flow<GenerationEvent> =
        when (request.selection.provider) {
            AiProvider.ANTHROPIC -> anthropic.generate(request)
            AiProvider.GEMINI -> gemini.generate(request)
            AiProvider.OPENAI -> openAi.generate(request)
            AiProvider.ON_DEVICE -> flowOf(GenerationEvent.Failed(AiError.InvalidRequest))
        }
}

/** Cleans up every provider's leftover uploads, each on its own: one failing does not keep the others from it. */
internal class ProviderUploadCleaner(
    private val cleaners: List<UploadCleaner>,
) : UploadCleaner {
    override suspend fun clean() = cleaners.forEach { suspendRunCatching { it.clean() } }
}

/** Checks each key with its own provider; a provider without keys ([AiProvider.usesKey]) accepts none. */
internal class ProviderKeyVerifier(
    private val anthropic: KeyCheck,
    private val gemini: KeyCheck,
    private val openAi: KeyCheck,
) : ApiKeyVerifier {
    override suspend fun verify(
        provider: AiProvider,
        key: ApiKey,
    ) = when (provider) {
        AiProvider.ANTHROPIC -> anthropic.verify(key)
        AiProvider.GEMINI -> gemini.verify(key)
        AiProvider.OPENAI -> openAi.verify(key)
        AiProvider.ON_DEVICE -> AiError.InvalidRequest
    }
}
