package de.vikueb.dlrglernen.domain.model

import java.text.Normalizer
import java.util.Locale

private val formatChars = Regex("\\p{Cf}+")
private val punctuation = Regex("\\p{P}+")
private val whitespace = Regex("\\s+")

/**
 * Text as compared by card matching and search: NFKC, format characters (e.g. soft hyphens) removed, punctuation as
 * word separator, whitespace collapsed, lowercased independent of the default locale.
 */
fun normalizeForSearch(text: String): String =
    Normalizer
        .normalize(text, Normalizer.Form.NFKC)
        .replace(formatChars, "")
        .replace(punctuation, " ")
        .replace(whitespace, " ")
        .trim()
        .lowercase(Locale.ROOT)
