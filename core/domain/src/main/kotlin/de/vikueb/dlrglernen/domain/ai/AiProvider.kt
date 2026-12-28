package de.vikueb.dlrglernen.domain.ai

/**
 * Whose AI answers the chat. Stored by [name]; the user brings a key for each cloud provider they use ([usesKey]).
 * What a provider can do is in [capabilities].
 */
enum class AiProvider(
    val usesKey: Boolean = true,
    val capabilities: AiCapabilities = AiCapabilities(),
) {
    /** Claude models. */
    ANTHROPIC,

    /** Google's Gemini models. */
    GEMINI,

    /** OpenAI's GPT models. */
    OPENAI,

    /**
     * A Gemma model running on the phone ([OnDeviceModel]): no key, nothing leaves the device. Its short context and
     * speed leave out whole documents and deck generation.
     */
    ON_DEVICE(usesKey = false, capabilities = AiCapabilities(wholeDocument = false, deckGeneration = false)),
    ;

    companion object {
        /** Installations from before the provider choice used Anthropic, so it stays the default. */
        val DEFAULT = ANTHROPIC

        /** The provider stored as [stored], or [DEFAULT] if there is none or it is unknown. */
        fun fromStored(stored: String?): AiProvider = entries.firstOrNull { it.name == stored } ?: DEFAULT
    }
}

/** What a provider can do beyond the card chat: send a [wholeDocument] with a question, generate decks. */
data class AiCapabilities(
    val wholeDocument: Boolean = true,
    val deckGeneration: Boolean = true,
)

/** A provider and the model tier to use with it. */
data class AiSelection(
    val provider: AiProvider,
    val model: AiModelChoice,
)
