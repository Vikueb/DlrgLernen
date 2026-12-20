package de.vikueb.dlrglernen.ui.settings

import androidx.annotation.StringRes
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.AiModelChoice

@get:StringRes
val AiModelChoice.title: Int
    get() =
        when (this) {
            AiModelChoice.BALANCED -> R.string.model_balanced_title
            AiModelChoice.THOROUGH -> R.string.model_thorough_title
            AiModelChoice.FAST -> R.string.model_fast_title
        }

@get:StringRes
val AiModelChoice.description: Int
    get() =
        when (this) {
            AiModelChoice.BALANCED -> R.string.model_balanced_desc
            AiModelChoice.THOROUGH -> R.string.model_thorough_desc
            AiModelChoice.FAST -> R.string.model_fast_desc
        }
