package de.vikueb.dlrglernen.domain.document

/** Most query terms a search uses; more would only add noise and time. */
const val MAX_QUERY_TERMS = 32

/**
 * German search terms: lowercase, umlauts folded (ä → a, ß → ss), stopwords left out, each word reduced by the
 * light CISTEM stemmer (Weissweiler & Fraser 2017), so "Seitenlage" and "Seitenlagen" meet. A hyphenated compound
 * ("Herz-Lungen-Wiederbelebung") counts as a whole and as its parts. Words of one letter are dropped, numbers kept.
 */
object GermanTerms {
    private val WORD = Regex("[\\p{L}\\p{N}]+(?:-[\\p{L}\\p{N}]+)*")

    /**
     * The terms of [text] in order (repetitions kept, they count for the term frequency). A hyphenated compound counts
     * as a whole and, with [compoundParts], also as its parts.
     */
    fun terms(
        text: String,
        compoundParts: Boolean = true,
    ): List<String> =
        WORD
            .findAll(fold(text))
            .flatMap { match ->
                val word = match.value
                if ('-' in word && compoundParts) {
                    val parts = word.split('-')
                    sequenceOf(parts.joinToString("")) + parts.asSequence()
                } else {
                    sequenceOf(word.replace("-", ""))
                }
            }.filter { (it.length > 1 || it[0].isDigit()) && it !in STOPWORDS }
            .map(::stem)
            .toList()

    /**
     * The words of [text] as stemmed parts, one list per word (a hyphenated compound has several parts), stopwords
     * kept: for matching phrases whether written with hyphens or apart.
     */
    fun words(text: String): List<List<String>> = WORD.findAll(fold(text)).map { match -> match.value.split('-').map(::stem) }.toList()

    /**
     * The query of weighted [parts] (text to weight): each term with the highest weight it has, the
     * [MAX_QUERY_TERMS] strongest kept (on equal weight the earlier ones).
     */
    fun weighted(
        parts: List<Pair<String, Double>>,
    ): Map<String, Double> = weightedTerms(parts.map { (text, weight) -> terms(text) to weight })

    /** [weighted] for parts already split into [terms]. */
    fun weightedTerms(parts: List<Pair<List<String>, Double>>): Map<String, Double> {
        val weights = LinkedHashMap<String, Double>()
        parts.forEach { (terms, weight) -> terms.forEach { term -> weights[term] = maxOf(weights[term] ?: 0.0, weight) } }
        return weights.entries
            .sortedByDescending { it.value }
            .take(MAX_QUERY_TERMS)
            .associateTo(LinkedHashMap()) { it.key to it.value }
    }

    /** Lowercase with German umlauts and ß folded. */
    fun fold(text: String): String =
        buildString(text.length) {
            text.lowercase().forEach { c ->
                when (c) {
                    'ä' -> append('a')
                    'ö' -> append('o')
                    'ü' -> append('u')
                    'ß' -> append("ss")
                    else -> append(c)
                }
            }
        }

    /** CISTEM for a [fold]ed word, case-insensitive variant (a final "t" is always removed). */
    fun stem(word: String): String {
        var w = if (word.startsWith("ge") && word.length >= GE_MIN_LENGTH) word.substring(2) else word
        w = w.replace("sch", "$").replace("ei", "%").replace("ie", "&")
        val s = StringBuilder(w.length)
        var i = 0
        while (i < w.length) {
            val c = w[i]
            if (i + 1 < w.length && w[i + 1] == c) {
                s.append(c).append('*')
                i += 2
            } else {
                s.append(c)
                i++
            }
        }
        while (s.length > MIN_STEM) {
            if (s.length > LONG_WORD && (s.endsWith("em") || s.endsWith("er") || s.endsWith("nd"))) {
                s.setLength(s.length - 2)
            } else if (s.last() == 't' || s.last() in "esn") {
                s.setLength(s.length - 1)
            } else {
                break
            }
        }
        for (j in 1 until s.length) if (s[j] == '*') s[j] = s[j - 1]
        val out = StringBuilder(s.length + 2)
        s.forEach { c ->
            when (c) {
                '&' -> out.append("ie")
                '%' -> out.append("ei")
                '$' -> out.append("sch")
                else -> out.append(c)
            }
        }
        return out.toString()
    }

    private const val GE_MIN_LENGTH = 6
    private const val MIN_STEM = 3
    private const val LONG_WORD = 5

    /** Common German function words, plus words that only point at the document ("Unterlage", "Seite"), folded. */
    private val STOPWORDS =
        (
            "aber alle allem allen aller alles als also am an ander andere anderen anderer anderes auch auf aus bei beim bin bis bist " +
                "da dabei damit dann das dass dem den denn der des dessen deshalb die dies diese diesem diesen dieser dieses doch dort " +
                "du durch ein eine einem einen einer eines er es etwa etwas euch euer fur gegen gibt hab habe haben hat hatte hier hin " +
                "ich ihm ihn ihr ihre ihrem ihren ihrer im in ins ist ja jede jedem jeden jeder jedes jetzt kann kannst konnen konnte " +
                "man mehr mein meine mich mir mit muss mussen nach nicht noch nun nur ob oder ohne sehr sein seine sich sie sind so " +
                "soll sollen sollte sondern um und uns unser unter vom von vor war waren warum was weil welche welchem welchen welcher " +
                "welches wenn wer werde werden wie wieder wir wird wo wurde wurden zu zum zur uber " +
                "dazu darin daruber erklar erklare steht stehen gemacht machen mache tue tun bitte genau eigentlich " +
                "unterlage unterlagen dokument skript text seite seiten"
        ).split(' ').toSet()
}
