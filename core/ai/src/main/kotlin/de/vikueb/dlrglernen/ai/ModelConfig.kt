package de.vikueb.dlrglernen.ai

import com.anthropic.models.beta.messages.BetaOutputConfig
import de.vikueb.dlrglernen.domain.ai.AiModelChoice

/** The only place that maps a model tier to a concrete model; update the ids here when new models ship. */
internal val AiModelChoice.modelId: String
    get() =
        when (this) {
            AiModelChoice.BALANCED -> "claude-sonnet-5-5"
            AiModelChoice.THOROUGH -> "claude-opus-5-5"
            AiModelChoice.FAST -> "claude-haiku-5-5"
        }

/** Thinking depth: low suits short chat answers; the thorough tier thinks a bit more. */
internal val AiModelChoice.effort: BetaOutputConfig.Effort
    get() = if (this == AiModelChoice.THOROUGH) BetaOutputConfig.Effort.MEDIUM else BetaOutputConfig.Effort.LOW

/**
 * Whether a refusal by the safety classifiers may be retried server-side on a fallback model. Haiku has no
 * server-side fallback (the API rejects the parameter there).
 */
internal val AiModelChoice.hasServerFallback: Boolean get() = this != AiModelChoice.FAST
