package de.vikueb.dlrglernen.domain.ai

import kotlinx.coroutines.flow.Flow

/** The user's AI settings that are not secret. */
interface AiSettings {
    /** The chosen model tier; [AiModelChoice.DEFAULT] until the user picks one. */
    val model: Flow<AiModelChoice>

    suspend fun setModel(choice: AiModelChoice)
}
