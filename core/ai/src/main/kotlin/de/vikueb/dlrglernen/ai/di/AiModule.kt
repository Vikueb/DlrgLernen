package de.vikueb.dlrglernen.ai.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.ai.AnthropicCardTutor
import de.vikueb.dlrglernen.ai.AnthropicClients
import de.vikueb.dlrglernen.ai.AnthropicDeckGenerator
import de.vikueb.dlrglernen.ai.AnthropicKeyVerifier
import de.vikueb.dlrglernen.ai.AnthropicUploads
import de.vikueb.dlrglernen.ai.ApiKeyVerifier
import de.vikueb.dlrglernen.ai.GeminiCardTutor
import de.vikueb.dlrglernen.ai.GeminiDeckGenerator
import de.vikueb.dlrglernen.ai.GeminiHttp
import de.vikueb.dlrglernen.ai.GeminiKeyVerifier
import de.vikueb.dlrglernen.ai.GeminiUploads
import de.vikueb.dlrglernen.ai.ProviderCardTutor
import de.vikueb.dlrglernen.ai.ProviderDeckGenerator
import de.vikueb.dlrglernen.ai.ProviderKeyVerifier
import de.vikueb.dlrglernen.ai.ProviderUploadCleaner
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.generation.DeckGenerator
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.domain.generation.UploadCleaner
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.Dispatchers
import java.time.Clock

@Module
@InstallIn(SingletonComponent::class)
internal object AiModule {
    @Provides
    fun cardTutor(secretStore: SecretStore): CardTutor =
        ProviderCardTutor(
            anthropic = AnthropicCardTutor(secretStore, AnthropicClients()),
            gemini = GeminiCardTutor(secretStore, GeminiHttp(), Dispatchers.IO),
        )

    @Provides
    fun anthropicUploads(
        secretStore: SecretStore,
        pendingUploads: PendingUploads,
        clock: Clock,
    ): AnthropicUploads = AnthropicUploads(secretStore, AnthropicClients(), pendingUploads, Dispatchers.IO, clock)

    @Provides
    fun geminiUploads(
        secretStore: SecretStore,
        pendingUploads: PendingUploads,
        clock: Clock,
    ): GeminiUploads = GeminiUploads(secretStore, GeminiHttp.forGeneration(), pendingUploads, Dispatchers.IO, clock)

    @Provides
    fun uploadCleaner(
        anthropic: AnthropicUploads,
        gemini: GeminiUploads,
    ): UploadCleaner = ProviderUploadCleaner(listOf(anthropic, gemini))

    @Provides
    fun deckGenerator(
        secretStore: SecretStore,
        anthropicUploads: AnthropicUploads,
        geminiUploads: GeminiUploads,
    ): DeckGenerator =
        ProviderDeckGenerator(
            anthropic = AnthropicDeckGenerator(secretStore, AnthropicClients.forGeneration(), anthropicUploads, Dispatchers.IO),
            gemini = GeminiDeckGenerator(secretStore, GeminiHttp.forGeneration(), geminiUploads, Dispatchers.IO),
        )

    @Provides
    fun apiKeyVerifier(): ApiKeyVerifier =
        ProviderKeyVerifier(
            anthropic = AnthropicKeyVerifier(AnthropicClients.forVerification(), Dispatchers.IO),
            gemini = GeminiKeyVerifier(GeminiHttp.forVerification(), Dispatchers.IO),
        )
}
