package de.vikueb.dlrglernen.domain.ai

/**
 * The model tier the user picked for the AI chat. Stored by [name]; the mapping to concrete model ids lives only in
 * `:core:ai`, so a model update needs no settings migration.
 */
enum class AiModelChoice {
    /** Sonnet: good explanations, fast, medium cost. */
    BALANCED,

    /** Opus: the most capable model, highest cost. */
    THOROUGH,

    /** Haiku: short answers, very fast, lowest cost. */
    FAST,
    ;

    companion object {
        /**
         * Opus, as decided in docs/TODO.md (architecture decisions): course questions touch medical guidelines, where
         * the most capable model is worth its cost; the user can switch to a cheaper tier in the settings.
         */
        val DEFAULT = THOROUGH

        /** The choice stored as [stored], or [DEFAULT] if there is none or it is unknown. */
        fun fromStored(stored: String?): AiModelChoice = entries.firstOrNull { it.name == stored } ?: DEFAULT
    }
}
