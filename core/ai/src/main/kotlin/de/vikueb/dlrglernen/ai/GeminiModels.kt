package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiModelChoice

/**
 * The only place that maps a model tier to a Gemini model; all stable as of 2026-12 (aistudio.google.com/docs/models,
 * docs/choosing-a-model). Carbon is left out: it is built for long asynchronous work, not a chat someone waits on.
 */
internal val AiModelChoice.geminiModelId: String
    get() =
        when (this) {
            AiModelChoice.BALANCED -> "gemini-helium"
            AiModelChoice.THOROUGH -> "gemini-4-neon"
            AiModelChoice.FAST -> "gemini-3.5-flash-lite"
        }

/** `thinkingConfig.thinkingLevel`: low suits short chat answers; the thorough tier thinks a bit more. */
internal val AiModelChoice.geminiThinkingLevel: String get() = if (this == AiModelChoice.THOROUGH) "MEDIUM" else "LOW"

/** Models without a free tier (aistudio.google.com/docs/pricing): their free-tier quota is 0. */
internal val GEMINI_PAID_ONLY_MODELS: Set<String> = setOf(AiModelChoice.THOROUGH.geminiModelId)
