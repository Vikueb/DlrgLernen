package de.vikueb.dlrglernen.domain.format

import de.vikueb.dlrglernen.domain.model.ValidationCode

/**
 * A single pass over untrusted JSON before it is parsed into a tree: the tree of a few MiB of tiny values (`[0,0,…]`)
 * or deep nesting would cost far more memory than the text. Counts containers and separators outside strings;
 * it does not check the syntax (the parser does).
 */
internal fun preScan(
    json: String,
    maxValues: Int,
): ValidationError? {
    var depth = 0
    var values = 0
    var inString = false
    var escaped = false
    for (char in json) {
        when {
            inString -> {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == '"' -> inString = false
                }
            }

            char == '"' -> {
                inString = true
            }

            char == '[' || char == '{' -> {
                if (++depth > MAX_DEPTH) return ValidationError("$", ValidationCode.NOT_JSON, "is nested too deeply")
                values++
            }

            char == ']' || char == '}' -> {
                depth--
            }

            char == ',' -> {
                values++
            }
        }
        if (values > maxValues) return ValidationError("$", ValidationCode.TOO_LARGE, "has too many values")
    }
    return null
}

/** How many containers and separators [preScan] lets through for these limits. */
internal val DeckFormatLimits.maxJsonValues: Int
    get() = (maxCards.toLong() * VALUES_PER_CARD + VALUES_PER_FILE).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

/** A valid deck file nests six levels deep (file, cards, card, flags, flag, links). */
private const val MAX_DEPTH = 16

/** Containers and separators a card at every limit needs, with room to spare (about 150 at most). */
private const val VALUES_PER_CARD = 200

/** The deck object and the file's own fields. */
private const val VALUES_PER_FILE = 50
