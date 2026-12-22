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
    /** What happens to a document cards are generated from. */
    @param:StringRes val generatePrivacy: Int,
    /** How the generation's cost estimate is meant (`%1$s`: month of the prices). */
    @param:StringRes val generateCostNote: Int,
    /** The provider's own conditions for using a key, if any (shown with the privacy notes). */
    @param:StringRes val terms: Int? = null,
)

val AiProvider.text: ProviderText
    get() =
        when (this) {
            AiProvider.ANTHROPIC -> ANTHROPIC_TEXT
            AiProvider.GEMINI -> GEMINI_TEXT
        }

private val ANTHROPIC_TEXT =
    ProviderText(
        name = R.string.provider_anthropic,
        organization = R.string.provider_org_anthropic,
        maskedKey = R.string.api_key_masked,
        keyPlaceholder = R.string.api_key_field_placeholder,
        keyFormatError = R.string.api_key_error_format,
        keyRejected = R.string.api_key_error_rejected,
        howTo = R.string.api_key_howto_body,
        keysPage = SourceLink("https://platform.claude.com/keys/api-keys"),
        cost = R.string.api_key_cost_body,
        privacy = R.string.api_key_privacy_body,
        generatePrivacy = R.string.generate_privacy,
        generateCostNote = R.string.generate_cost_note,
    )

private val GEMINI_TEXT =
    ProviderText(
        name = R.string.provider_gemini,
        organization = R.string.provider_org_gemini,
        maskedKey = R.string.api_key_masked_gemini,
        keyPlaceholder = R.string.api_key_field_placeholder_gemini,
        keyFormatError = R.string.api_key_error_format_gemini,
        keyRejected = R.string.api_key_error_rejected_gemini,
        howTo = R.string.api_key_howto_body_gemini,
        keysPage = SourceLink("https://aistudio.google.com/apikey"),
        cost = R.string.api_key_cost_body_gemini,
        privacy = R.string.api_key_privacy_body_gemini,
        generatePrivacy = R.string.generate_privacy_gemini,
        generateCostNote = R.string.generate_cost_note_gemini,
        terms = R.string.gemini_terms,
    )
