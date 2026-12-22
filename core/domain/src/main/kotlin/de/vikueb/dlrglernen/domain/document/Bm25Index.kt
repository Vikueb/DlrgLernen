package de.vikueb.dlrglernen.domain.document

import kotlin.math.ln

/** A passage with its relevance for a query. */
data class ScoredPassage(
    val passage: SourcePassage,
    val score: Double,
)

/**
 * Okapi BM25 over the [GermanTerms] of [passages], held in memory (≈ 1 000 passages for 1 MiB of text). Built once
 * per set of documents; a search only touches the passages that contain a query term.
 */
class Bm25Index(
    val passages: List<SourcePassage>,
    private val k1: Double = 1.2,
    private val b: Double = 0.75,
) {
    /** Per term: the passages (by position in [passages]) containing it and how often. */
    private val postings = HashMap<String, MutableList<Posting>>()
    private val lengths = IntArray(passages.size)
    private val averageLength: Double

    init {
        passages.forEachIndexed { index, passage ->
            val terms = GermanTerms.terms(passage.text)
            lengths[index] = terms.size
            terms.groupingBy { it }.eachCount().forEach { (term, count) ->
                postings.getOrPut(term) { mutableListOf() } +=
                    Posting(index, count)
            }
        }
        averageLength = if (passages.isEmpty()) 0.0 else lengths.average().coerceAtLeast(1.0)
    }

    /** The passages matching [query] (term to weight), best first; passages without a query term are left out. */
    fun rank(query: Map<String, Double>): List<ScoredPassage> =
        scores(query).entries.sortedByDescending { it.value }.map { ScoredPassage(passages[it.key], it.value) }

    /** Score per matching passage (by position in [passages]). */
    internal fun scores(query: Map<String, Double>): Map<Int, Double> {
        val scores = HashMap<Int, Double>()
        query.forEach { (term, weight) ->
            val list = postings[term] ?: return@forEach
            val idf = ln(1 + (passages.size - list.size + HALF) / (list.size + HALF))
            list.forEach { (index, count) ->
                val norm = k1 * (1 - b + b * lengths[index] / averageLength)
                scores[index] = (scores[index] ?: 0.0) + weight * idf * count * (k1 + 1) / (count + norm)
            }
        }
        return scores
    }

    private data class Posting(
        val index: Int,
        val count: Int,
    )

    private companion object {
        const val HALF = 0.5
    }
}
