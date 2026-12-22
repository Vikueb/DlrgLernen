package de.vikueb.dlrglernen.domain.ai

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** The user's AI settings that are not secret. Each provider keeps its own model tier. */
interface AiSettings {
    /** The active provider; [AiProvider.DEFAULT] until the user picks one. */
    val provider: Flow<AiProvider>

    /** The model tier chosen for [provider]; [AiModelChoice.DEFAULT] until the user picks one. */
    fun model(provider: AiProvider): Flow<AiModelChoice>

    suspend fun setProvider(provider: AiProvider)

    suspend fun setModel(
        provider: AiProvider,
        choice: AiModelChoice,
    )
}

/** The active provider with its model tier. */
@OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
fun AiSettings.selection(): Flow<AiSelection> = provider.flatMapLatest { provider -> model(provider).map { AiSelection(provider, it) } }
