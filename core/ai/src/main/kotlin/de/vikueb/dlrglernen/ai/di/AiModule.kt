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
import de.vikueb.dlrglernen.ai.GeminiHttp
import de.vikueb.dlrglernen.ai.GeminiKeyVerifier
import de.vikueb.dlrglernen.ai.ProviderCardTutor
import de.vikueb.dlrglernen.ai.ProviderKeyVerifier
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
    fun uploads(
        secretStore: SecretStore,
        pendingUploads: PendingUploads,
        clock: Clock,
    ): AnthropicUploads = AnthropicUploads(secretStore, AnthropicClients(), pendingUploads, Dispatchers.IO, clock)

    @Provides
    fun uploadCleaner(uploads: AnthropicUploads): UploadCleaner = uploads

    @Provides
    fun deckGenerator(
        secretStore: SecretStore,
        uploads: AnthropicUploads,
    ): DeckGenerator = AnthropicDeckGenerator(secretStore, AnthropicClients.forGeneration(), uploads, Dispatchers.IO)

    @Provides
    fun apiKeyVerifier(): ApiKeyVerifier =
        ProviderKeyVerifier(
            anthropic = AnthropicKeyVerifier(AnthropicClients.forVerification(), Dispatchers.IO),
            gemini = GeminiKeyVerifier(GeminiHttp.forVerification(), Dispatchers.IO),
        )
}
