package de.vikueb.dlrglernen.domain.ai

/** Whose AI answers the chat. Stored by [name]; the user brings a key for each provider they use. */
enum class AiProvider {
    /** Claude models; also the only provider of the card generation. */
    ANTHROPIC,

    /** Google's Gemini models (chat only). */
    GEMINI,
    ;

    companion object {
        /** Installations from before the provider choice used Anthropic, so it stays the default. */
        val DEFAULT = ANTHROPIC

        /** The provider stored as [stored], or [DEFAULT] if there is none or it is unknown. */
        fun fromStored(stored: String?): AiProvider = entries.firstOrNull { it.name == stored } ?: DEFAULT
    }
}

/** A provider and the model tier to use with it. */
data class AiSelection(
    val provider: AiProvider,
    val model: AiModelChoice,
)
