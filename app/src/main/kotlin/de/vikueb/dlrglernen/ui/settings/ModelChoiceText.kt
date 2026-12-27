package de.vikueb.dlrglernen.ui.settings

import androidx.annotation.StringRes
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider

/** The tier's name with [provider]'s model in brackets; the tier words are the same for every provider. */
@StringRes
fun AiModelChoice.title(provider: AiProvider): Int =
    when (provider) {
        AiProvider.ANTHROPIC -> {
            when (this) {
                AiModelChoice.BALANCED -> R.string.model_balanced_title
                AiModelChoice.THOROUGH -> R.string.model_thorough_title
                AiModelChoice.FAST -> R.string.model_fast_title
            }
        }

        AiProvider.GEMINI -> {
            when (this) {
                AiModelChoice.BALANCED -> R.string.model_balanced_title_gemini
                AiModelChoice.THOROUGH -> R.string.model_thorough_title_gemini
                AiModelChoice.FAST -> R.string.model_fast_title_gemini
            }
        }

        AiProvider.OPENAI -> {
            when (this) {
                AiModelChoice.BALANCED -> R.string.model_balanced_title_openai
                AiModelChoice.THOROUGH -> R.string.model_thorough_title_openai
                AiModelChoice.FAST -> R.string.model_fast_title_openai
            }
        }

        AiProvider.ON_DEVICE -> {
            noTiers()
        }
    }

/** What the tier means; OpenAI's tiers are described like Anthropic's (paid only, no free tier). */
@StringRes
fun AiModelChoice.description(provider: AiProvider): Int =
    when (provider) {
        AiProvider.ANTHROPIC, AiProvider.OPENAI -> {
            when (this) {
                AiModelChoice.BALANCED -> R.string.model_balanced_desc
                AiModelChoice.THOROUGH -> R.string.model_thorough_desc
                AiModelChoice.FAST -> R.string.model_fast_desc
            }
        }

        AiProvider.GEMINI -> {
            when (this) {
                AiModelChoice.BALANCED -> R.string.model_balanced_desc_gemini
                AiModelChoice.THOROUGH -> R.string.model_thorough_desc_gemini
                AiModelChoice.FAST -> R.string.model_fast_desc_gemini
            }
        }

        AiProvider.ON_DEVICE -> {
            noTiers()
        }
    }

/** The on-device model is chosen by the device, not by tier; its settings show no tier choice. */
private fun noTiers(): Nothing = throw IllegalArgumentException("the on-device model has no tiers")
