package de.vikueb.dlrglernen.ai.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.ai.AnthropicCardTutor
import de.vikueb.dlrglernen.ai.AnthropicClients
import de.vikueb.dlrglernen.ai.AnthropicDeckGenerator
import de.vikueb.dlrglernen.ai.AnthropicKeyVerifier
import de.vikueb.dlrglernen.ai.ApiKeyVerifier
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.generation.DeckGenerator
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.Dispatchers

@Module
@InstallIn(SingletonComponent::class)
internal object AiModule {
    @Provides
    fun cardTutor(secretStore: SecretStore): CardTutor = AnthropicCardTutor(secretStore, AnthropicClients())

    @Provides
    fun deckGenerator(
        secretStore: SecretStore,
        pendingUploads: PendingUploads,
    ): DeckGenerator = AnthropicDeckGenerator(secretStore, AnthropicClients.forGeneration(), pendingUploads, Dispatchers.IO)

    @Provides
    fun apiKeyVerifier(): ApiKeyVerifier = AnthropicKeyVerifier(AnthropicClients.forVerification(), Dispatchers.IO)
}
