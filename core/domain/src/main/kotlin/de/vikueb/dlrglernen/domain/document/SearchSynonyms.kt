package de.vikueb.dlrglernen.domain.document

/**
 * Groups of words that mean the same in a search ("Reanimation" and "Herz-Lungen-Wiederbelebung"), applied to the
 * query only. A word of a group brings the other words of its group at [EXPANSION_WEIGHT] of its own weight, at most
 * [MAX_EXPANSIONS] of them (the first listed first). One-way words (after `<-`) only bring the group's words, never the
 * reverse. Words match by their [stemmed][GermanTerms.stem] parts, so "HWS Stützkragen" matches "HWS-Stützkragen";
 * a word must match whole words of the question, so a part of a compound ("Kreislauf" in
 * "Herz-Kreislauf-Stillstand") triggers nothing. An added hyphenated word is added as a whole, without its parts. The
 * bundled list ([DEFAULT]) is `synonyms.txt` next to this class; its header describes the format.
 */
class SearchSynonyms private constructor(
    private val groups: List<Group>,
) {
    /** The number of groups. */
    val size: Int get() = groups.size

    /** The words (as index terms) the groups add to a query of [text]. */
    fun expansions(text: String): List<List<String>> {
        val words = GermanTerms.words(text)
        return groups.flatMap { group ->
            val present = (group.words + group.oneWay).filter { words.containsPhrase(it.key) }
            if (present.isEmpty()) emptyList() else (group.words - present.toSet()).take(MAX_EXPANSIONS).map(Word::terms)
        }
    }

    /**
     * [GermanTerms.weighted] for [parts] (text to weight), plus the expansions of each part at [EXPANSION_WEIGHT] of its
     * weight: only terms not in the query yet, at most [MAX_EXPANSION_TERMS] (strongest first), so they never push out
     * the query's own terms.
     */
    fun weighted(parts: List<Pair<String, Double>>): Map<String, Double> {
        val own = GermanTerms.weighted(parts)
        val added =
            GermanTerms
                .weightedTerms(parts.flatMap { (text, weight) -> expansions(text).map { it to weight * EXPANSION_WEIGHT } })
                .filterKeys { it !in own }
                .entries
                .take(MAX_EXPANSION_TERMS)
        return own + added.associate { it.key to it.value }
    }

    /** A word of the list: its stemmed parts for matching and its index terms for searching. */
    private data class Word(
        val key: List<String>,
        val terms: List<String>,
    )

    private data class Group(
        val words: List<Word>,
        val oneWay: List<Word>,
    )

    companion object {
        /**
         * The weight of an added word relative to the user's own: the lowest that lets a synonym of the question decide
         * a match (selectPassages lets only weights from 0.5 decide). Golden set San A (2026-12-23): 0.7 finds the
         * same, 1.0 one more synonym question but would weigh synonyms like the user's own words; see
         * docs/design/phase8-document-search.md §8.
         */
        const val EXPANSION_WEIGHT = 0.5

        /** Most words one group adds: a long group must not drown the question. */
        const val MAX_EXPANSIONS = 4

        /** Most terms all expansions of a query add, on top of its own terms. */
        const val MAX_EXPANSION_TERMS = 8

        private const val RESOURCE = "/de/vikueb/dlrglernen/domain/document/synonyms.txt"
        private const val ONE_WAY = "<-"

        /** No synonyms. */
        val NONE = SearchSynonyms(emptyList())

        /** The bundled list. */
        val DEFAULT: SearchSynonyms by lazy {
            // An absolute path: R8 may move this class to another package.
            val stream = checkNotNull(SearchSynonyms::class.java.getResourceAsStream(RESOURCE)) { "$RESOURCE is missing" }
            parse(stream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        }

        /**
         * Reads groups: one per line, words separated by commas, one-way words after `<-`; empty lines and lines
         * starting with `#` are skipped. Rejects a group without two words (a one-way word counts), a word that is
         * only stopwords and a word in two places.
         */
        fun parse(text: String): SearchSynonyms {
            val seen = HashSet<List<String>>()

            fun words(list: String) =
                list.split(',').map(String::trim).filter(String::isNotEmpty).map { word ->
                    val terms = GermanTerms.terms(word, compoundParts = false)
                    require(terms.isNotEmpty()) { "„$word“ has no search terms" }
                    Word(GermanTerms.words(word).flatten(), terms).also { require(seen.add(it.key)) { "„$word“ is listed twice" } }
                }
            val groups =
                text
                    .lineSequence()
                    .map(String::trim)
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .map { line ->
                        val group = Group(words(line.substringBefore(ONE_WAY)), words(line.substringAfter(ONE_WAY, "")))
                        require(
                            group.words.isNotEmpty() && group.words.size + group.oneWay.size >= 2,
                        ) { "„$line“ needs at least two words" }
                        group
                    }.toList()
            return SearchSynonyms(groups)
        }

        /** Whether [phrase] equals whole consecutive words of this text (a compound's parts all or none). */
        private fun List<List<String>>.containsPhrase(phrase: List<String>): Boolean =
            indices.any { start ->
                var matched = 0
                var end = start
                while (end < size && matched < phrase.size) {
                    val word = this[end]
                    if (matched + word.size > phrase.size || phrase.subList(matched, matched + word.size) != word) return@any false
                    matched += word.size
                    end++
                }
                matched == phrase.size
            }
    }
}
