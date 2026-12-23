package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiModelChoice

/**
 * The only place that maps a model tier to an OpenAI model; the flagship models as of 2026-12
 * (developers.openai.com/api/docs/models). Luna costs as much as Haiku, Sol as much as Sonnet; Astra is OpenAI's
 * flagship "for your hardest projects".
 */
internal val AiModelChoice.openAiModelId: String
    get() =
        when (this) {
            AiModelChoice.BALANCED -> "gpt-6.2-sol"
            AiModelChoice.THOROUGH -> "gpt-6.3-astra"
            AiModelChoice.FAST -> "gpt-6-luna"
        }

/**
 * `reasoning.effort` of the chat: low suits short chat answers; the thorough tier thinks a bit more. `none` is never
 * used: Sol rejects it, Astra starts at `low`.
 */
internal val AiModelChoice.openAiEffort: String get() = if (this == AiModelChoice.THOROUGH) "medium" else "low"
