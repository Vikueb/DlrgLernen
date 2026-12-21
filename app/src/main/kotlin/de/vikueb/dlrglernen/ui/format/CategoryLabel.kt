package de.vikueb.dlrglernen.ui.format

import androidx.annotation.StringRes
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.DeckCategory

/** The German name of the category. */
@get:StringRes
val DeckCategory.label: Int
    get() =
        when (this) {
            DeckCategory.SCHWIMMEN -> R.string.category_schwimmen
            DeckCategory.RETTUNGSSCHWIMMEN -> R.string.category_rettungsschwimmen
            DeckCategory.SANITAETSWESEN -> R.string.category_sanitaetswesen
            DeckCategory.EINSATZ -> R.string.category_einsatz
            DeckCategory.VERWALTUNG -> R.string.category_verwaltung
            DeckCategory.SONSTIGES -> R.string.category_sonstiges
        }
