package de.vikueb.dlrglernen.domain.ai

/**
 * The model tier the user picked for a provider. Stored by [name]; the mapping to concrete model ids per [AiProvider]
 * lives only in `:core:ai`, so a model update needs no settings migration.
 */
enum class AiModelChoice {
    /** Good explanations, fast, medium cost (Sonnet, Gemini Helium). */
    BALANCED,

    /** The most capable chat model, highest cost (Opus, Gemini 4 Neon). */
    THOROUGH,

    /** Short answers, very fast, lowest cost (Haiku, Gemini 3.5 Flash-Lite). */
    FAST,
    ;

    companion object {
        /** Decided by the user: good answers at moderate cost; the other tiers stay selectable. */
        val DEFAULT = BALANCED

        /** The choice stored as [stored], or [DEFAULT] if there is none or it is unknown. */
        fun fromStored(stored: String?): AiModelChoice = entries.firstOrNull { it.name == stored } ?: DEFAULT
    }
}
