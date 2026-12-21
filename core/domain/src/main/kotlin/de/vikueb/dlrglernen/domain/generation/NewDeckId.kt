package de.vikueb.dlrglernen.domain.generation

import de.vikueb.dlrglernen.domain.model.DeckId
import java.text.Normalizer
import kotlin.random.Random

private const val MAX_SLUG = 40
private const val SUFFIX_BYTES = 3
private val UMLAUTS = mapOf('ä' to "ae", 'ö' to "oe", 'ü' to "ue", 'ß' to "ss")
private val NOT_SLUG = Regex("[^a-z0-9]+")
private val COMBINING = Regex("\\p{M}+")

/**
 * The id of a new deck created from a document: an ASCII slug of [title] (ä → ae, ß → ss, at most 40 characters)
 * and six random hex digits, rolled again while it is in [reserved] (ignoring case).
 */
fun newDeckId(
    title: String,
    reserved: Set<DeckId>,
    random: Random = Random.Default,
): DeckId {
    val replaced = title.lowercase().map { UMLAUTS[it] ?: it.toString() }.joinToString("")
    val ascii = Normalizer.normalize(replaced, Normalizer.Form.NFD).replace(COMBINING, "")
    val slug =
        ascii
            .replace(NOT_SLUG, "-")
            .trim('-')
            .take(MAX_SLUG)
            .trim('-')
            .ifEmpty { "deck" }
    val taken = reserved.map { it.value.lowercase() }.toSet()
    return generateSequence { DeckId("$slug-${random.nextBytes(SUFFIX_BYTES).toHexString()}") }.first { it.value !in taken }
}
