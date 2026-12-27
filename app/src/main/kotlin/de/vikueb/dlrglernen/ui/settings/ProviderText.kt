package de.vikueb.dlrglernen.ui.settings

import androidx.annotation.StringRes
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.model.SourceLink

/** The app's texts that differ per provider; everything else on the AI screens is shared. */
data class ProviderText(
    /** The product, e.g. in the provider choice ("Google Gemini"). */
    @param:StringRes val name: Int,
    /** The company that receives the data and bills it ("Google"); fills the `%1$s` of shared texts. */
    @param:StringRes val organization: Int,
    /** About the key; null for a provider without one ([AiProvider.usesKey]). */
    val key: KeyText?,
    /** About generating decks; null for a provider that cannot ([de.vikueb.dlrglernen.domain.ai.AiCapabilities]). */
    val generation: GenerationText?,
    /** How long follow-up questions on a whole document read the provider's cache ("innerhalb einer Stunde"), if they do. */
    @param:StringRes val cacheWindow: Int?,
    /** The provider's own conditions for using a key, if any (shown with the privacy notes). */
    @param:StringRes val terms: Int? = null,
    /** What the settings point out about how the provider uses the data, if anything. */
    val dataUse: DataUseNotice? = null,
)

/** The texts of a provider's key screen. */
data class KeyText(
    /** A stored key's last characters, e.g. "sk-ant-…AB12". */
    @param:StringRes val maskedKey: Int,
    @param:StringRes val keyPlaceholder: Int,
    @param:StringRes val keyFormatError: Int,
    @param:StringRes val keyRejected: Int,
    @param:StringRes val howTo: Int,
    /** Where keys are created; shown as its host only. */
    val keysPage: SourceLink,
    @param:StringRes val cost: Int,
    @param:StringRes val privacy: Int,
)

/** The texts of generating decks with a provider. */
data class GenerationText(
    /** What happens to a document cards are generated from. */
    @param:StringRes val privacy: Int,
    /** How the generation's cost estimate is meant (`%1$s`: month of the prices). */
    @param:StringRes val costNote: Int,
)

/** A notice titled [title] made of the paragraphs [lines]. */
data class DataUseNotice(
    @param:StringRes val title: Int,
    val lines: List<Int>,
)

val AiProvider.text: ProviderText
    get() =
        when (this) {
            AiProvider.ANTHROPIC -> ANTHROPIC_TEXT
            AiProvider.GEMINI -> GEMINI_TEXT
            AiProvider.OPENAI -> OPENAI_TEXT
            AiProvider.ON_DEVICE -> ON_DEVICE_TEXT
        }

/** The key texts of a provider that [AiProvider.usesKey]; only its key screen asks. */
val AiProvider.keyText: KeyText get() = checkNotNull(text.key) { "$this takes no key" }

/** The generation texts of a provider that can generate decks; only the generate screen asks. */
val AiProvider.generationText: GenerationText get() = checkNotNull(text.generation) { "$this generates no decks" }

private val ANTHROPIC_TEXT =
    ProviderText(
        name = R.string.provider_anthropic,
        organization = R.string.provider_org_anthropic,
        key =
            KeyText(
                maskedKey = R.string.api_key_masked,
                keyPlaceholder = R.string.api_key_field_placeholder,
                keyFormatError = R.string.api_key_error_format,
                keyRejected = R.string.api_key_error_rejected,
                howTo = R.string.api_key_howto_body,
                keysPage = SourceLink("https://platform.claude.com/keys/api-keys"),
                cost = R.string.api_key_cost_body,
                privacy = R.string.api_key_privacy_body,
            ),
        generation = GenerationText(privacy = R.string.generate_privacy, costNote = R.string.generate_cost_note),
        cacheWindow = R.string.chat_whole_cache_hour,
    )

private val GEMINI_TEXT =
    ProviderText(
        name = R.string.provider_gemini,
        organization = R.string.provider_org_gemini,
        key =
            KeyText(
                maskedKey = R.string.api_key_masked_gemini,
                keyPlaceholder = R.string.api_key_field_placeholder_gemini,
                keyFormatError = R.string.api_key_error_format_gemini,
                keyRejected = R.string.api_key_error_rejected_gemini,
                howTo = R.string.api_key_howto_body_gemini,
                keysPage = SourceLink("https://aistudio.google.com/apikey"),
                cost = R.string.api_key_cost_body_gemini,
                privacy = R.string.api_key_privacy_body_gemini,
            ),
        generation = GenerationText(privacy = R.string.generate_privacy_gemini, costNote = R.string.generate_cost_note_gemini),
        cacheWindow = null,
        terms = R.string.gemini_terms,
        dataUse =
            DataUseNotice(
                R.string.settings_gemini_title,
                listOf(R.string.settings_gemini_body, R.string.gemini_terms, R.string.settings_gemini_paid_for_others),
            ),
    )

private val OPENAI_TEXT =
    ProviderText(
        name = R.string.provider_openai,
        organization = R.string.provider_org_openai,
        key =
            KeyText(
                maskedKey = R.string.api_key_masked_openai,
                keyPlaceholder = R.string.api_key_field_placeholder_openai,
                keyFormatError = R.string.api_key_error_format_openai,
                keyRejected = R.string.api_key_error_rejected_openai,
                howTo = R.string.api_key_howto_body_openai,
                keysPage = SourceLink("https://platform.openai.com/api-keys"),
                cost = R.string.api_key_cost_body_openai,
                privacy = R.string.api_key_privacy_body_openai,
            ),
        generation = GenerationText(privacy = R.string.generate_privacy_openai, costNote = R.string.generate_cost_note_openai),
        cacheWindow = R.string.chat_whole_cache_half_hour,
        terms = R.string.openai_terms,
        dataUse = DataUseNotice(R.string.settings_openai_title, listOf(R.string.settings_openai_body, R.string.openai_terms)),
    )

/** Nothing leaves the phone: no key, no costs, no generation (docs/design/phase9-on-device.md). */
private val ON_DEVICE_TEXT =
    ProviderText(
        name = R.string.provider_on_device,
        organization = R.string.provider_org_on_device,
        key = null,
        generation = null,
        cacheWindow = null,
    )
