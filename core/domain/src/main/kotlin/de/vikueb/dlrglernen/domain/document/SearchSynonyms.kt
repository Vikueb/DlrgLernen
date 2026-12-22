package de.vikueb.dlrglernen.domain.document

/**
 * Groups of words that mean the same in a search ("Reanimation" and "Herz-Lungen-Wiederbelebung"), applied to the
 * query only: a word of a group brings the other words of its group, [stemmed][GermanTerms.terms] like the index, at
 * [EXPANSION_WEIGHT] of the word's own weight and at most [MAX_EXPANSIONS] of them (the first listed first). A word may
 * be a phrase ("stabile Seitenlage"), which matches only as a whole. The bundled list ([DEFAULT]) is
 * `synonyms.txt` next to this class; its header describes the format.
 */
class SearchSynonyms private constructor(
    private val groups: List<List<List<String>>>,
) {
    /** The number of groups. */
    val size: Int get() = groups.size

    /** The words (as terms) the groups add to a query of [terms]; words already in it are not added again. */
    fun expansions(terms: List<String>): List<List<String>> =
        groups.flatMap { group ->
            val (present, others) = group.partition { terms.containsPhrase(it) }
            if (present.isEmpty()) emptyList() else others.take(MAX_EXPANSIONS)
        }

    /** [GermanTerms.weighted] for [parts] (text to weight), plus their expansions at [EXPANSION_WEIGHT] of the part's. */
    fun weighted(parts: List<Pair<String, Double>>): Map<String, Double> {
        val terms = parts.map { (text, weight) -> GermanTerms.terms(text) to weight }
        return GermanTerms.weightedTerms(
            terms + terms.flatMap { (part, weight) -> expansions(part).map { it to weight * EXPANSION_WEIGHT } },
        )
    }

    companion object {
        /**
         * The weight of an added word relative to the user's own. Golden set San A (2026-12-23): below 0.5 a synonym
         * of the question cannot decide a match (selectPassages lets only weights from 0.5 decide), above it the
         * tuned set loses a question; see docs/design/phase8-document-search.md §8.
         */
        const val EXPANSION_WEIGHT = 0.5

        /** Most words one group adds: a long group must not drown the question. */
        const val MAX_EXPANSIONS = 4

        private const val RESOURCE = "/de/vikueb/dlrglernen/domain/document/synonyms.txt"

        /** No synonyms. */
        val NONE = SearchSynonyms(emptyList())

        /** The bundled list. */
        val DEFAULT: SearchSynonyms by lazy {
            // An absolute path: R8 may move this class to another package.
            val stream = checkNotNull(SearchSynonyms::class.java.getResourceAsStream(RESOURCE)) { "$RESOURCE is missing" }
            parse(stream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        }

        /**
         * Reads groups: one per line, words separated by commas; empty lines and lines starting with `#` are skipped.
         * Rejects a group of one word, a word that is only stopwords and a word in two groups.
         */
        fun parse(text: String): SearchSynonyms {
            val seen = HashSet<List<String>>()
            val groups =
                text
                    .lineSequence()
                    .map(String::trim)
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .map { line ->
                        val words = line.split(',').map(String::trim).filter(String::isNotEmpty)
                        val group =
                            words.map { word ->
                                GermanTerms.terms(word).also { require(it.isNotEmpty()) { "„$word“ has no search terms" } }
                            }
                        require(group.distinct().size >= 2) { "„$line“ needs at least two words" }
                        group.distinct().forEach { require(seen.add(it)) { "„${words[group.indexOf(it)]}“ is in two groups" } }
                        group.distinct()
                    }.toList()
            return SearchSynonyms(groups)
        }

        private fun List<String>.containsPhrase(phrase: List<String>): Boolean =
            phrase.size <= size && (0..size - phrase.size).any { start -> phrase.indices.all { this[start + it] == phrase[it] } }
    }
}
