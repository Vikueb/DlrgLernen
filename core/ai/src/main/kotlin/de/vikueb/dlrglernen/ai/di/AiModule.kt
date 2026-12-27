package de.vikueb.dlrglernen.ai.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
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
import de.vikueb.dlrglernen.ai.LiteRtLoader
import de.vikueb.dlrglernen.ai.LocalLlmHost
import de.vikueb.dlrglernen.ai.OnDeviceCardTutor
import de.vikueb.dlrglernen.ai.OpenAiCardTutor
import de.vikueb.dlrglernen.ai.OpenAiDeckGenerator
import de.vikueb.dlrglernen.ai.OpenAiHttp
import de.vikueb.dlrglernen.ai.OpenAiKeyVerifier
import de.vikueb.dlrglernen.ai.OpenAiUploads
import de.vikueb.dlrglernen.ai.ProviderCardTutor
import de.vikueb.dlrglernen.ai.ProviderDeckGenerator
import de.vikueb.dlrglernen.ai.ProviderKeyVerifier
import de.vikueb.dlrglernen.ai.ProviderUploadCleaner
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.ai.OnDeviceModels
import de.vikueb.dlrglernen.domain.generation.DeckGenerator
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.domain.generation.UploadCleaner
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object AiModule {
    @Provides
    fun cardTutor(
        secretStore: SecretStore,
        onDeviceModels: OnDeviceModels,
        localLlmHost: LocalLlmHost,
    ): CardTutor =
        ProviderCardTutor(
            anthropic = AnthropicCardTutor(secretStore, AnthropicClients()),
            gemini = GeminiCardTutor(secretStore, GeminiHttp(), Dispatchers.IO),
            openAi = OpenAiCardTutor(secretStore, OpenAiHttp(), Dispatchers.IO),
            onDevice = OnDeviceCardTutor(onDeviceModels::installedFile, localLlmHost),
        )

    /** One per app: it holds the loaded model (gigabytes) and lets one question at a time use it. */
    @Provides
    @Singleton
    fun localLlmHost(
        @ApplicationContext context: Context,
    ): LocalLlmHost =
        LocalLlmHost(
            LiteRtLoader(File(context.cacheDir, "litert"), Dispatchers.IO),
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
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
    fun openAiUploads(
        secretStore: SecretStore,
        pendingUploads: PendingUploads,
        clock: Clock,
    ): OpenAiUploads = OpenAiUploads(secretStore, OpenAiHttp.forGeneration(), pendingUploads, Dispatchers.IO, clock)

    @Provides
    fun uploadCleaner(
        anthropic: AnthropicUploads,
        gemini: GeminiUploads,
        openAi: OpenAiUploads,
    ): UploadCleaner = ProviderUploadCleaner(listOf(anthropic, gemini, openAi))

    @Provides
    fun deckGenerator(
        secretStore: SecretStore,
        anthropicUploads: AnthropicUploads,
        geminiUploads: GeminiUploads,
        openAiUploads: OpenAiUploads,
    ): DeckGenerator =
        ProviderDeckGenerator(
            anthropic = AnthropicDeckGenerator(secretStore, AnthropicClients.forGeneration(), anthropicUploads, Dispatchers.IO),
            gemini = GeminiDeckGenerator(secretStore, GeminiHttp.forGeneration(), geminiUploads, Dispatchers.IO),
            openAi = OpenAiDeckGenerator(secretStore, OpenAiHttp.forGeneration(), openAiUploads, Dispatchers.IO),
        )

    @Provides
    fun apiKeyVerifier(): ApiKeyVerifier =
        ProviderKeyVerifier(
            anthropic = AnthropicKeyVerifier(AnthropicClients.forVerification(), Dispatchers.IO),
            gemini = GeminiKeyVerifier(GeminiHttp.forVerification(), Dispatchers.IO),
            openAi = OpenAiKeyVerifier(OpenAiHttp.forVerification(), Dispatchers.IO),
        )
}
