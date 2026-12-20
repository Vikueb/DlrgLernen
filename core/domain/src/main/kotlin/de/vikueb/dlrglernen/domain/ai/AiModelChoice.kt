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
        /** Sonnet, decided by the user: good answers at moderate cost; Opus and Haiku stay selectable. */
        val DEFAULT = BALANCED

        /** The choice stored as [stored], or [DEFAULT] if there is none or it is unknown. */
        fun fromStored(stored: String?): AiModelChoice = entries.firstOrNull { it.name == stored } ?: DEFAULT
    }
}
