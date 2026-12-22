package de.vikueb.dlrglernen.domain.document

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class SearchSynonymsTest {
    private val synonyms =
        SearchSynonyms.parse(
            """
            # Kommentar
            Herz-Lungen-Wiederbelebung, HLW, Reanimation

            HWS-Stützkragen, Halskrause
            Schlaganfall, Apoplex, Stroke, Hirninfarkt, Insult, Hirnschlag
            Kreislauf, Circulation
            Insektenstich <- Wespenstich, Bienenstich
            """.trimIndent(),
        )

    private fun expand(text: String) = synonyms.expansions(text)

    private fun whole(text: String) = GermanTerms.terms(text, compoundParts = false)

    @Test
    fun aWordBringsTheOtherWordsOfItsGroupStemmedLikeTheIndex() {
        assertThat(expand("Wie geht eine Reanimation?"))
            .containsExactly(whole("Herz-Lungen-Wiederbelebung"), whole("HLW"))
            .inOrder()
    }

    @Test
    fun aHyphenatedWordIsAddedAsAWholeWithoutItsParts() {
        assertThat(expand("Reanimation").first()).containsExactly(GermanTerms.stem("herzlungenwiederbelebung"))
    }

    @Test
    fun inflectedFormsMatchToo() {
        assertThat(expand("Reanimationen")).isNotEmpty()
    }

    @Test
    fun aHyphenatedWordAlsoMatchesWrittenApart() {
        assertThat(expand("Wann kommt ein HWS Stützkragen?")).containsExactly(whole("Halskrause"))
        assertThat(expand("Wann kommt ein HWS-Stützkragen?")).containsExactly(whole("Halskrause"))
        assertThat(expand("Wann kommt ein Stützkragen?")).isEmpty()
    }

    @Test
    fun aPartOfACompoundDoesNotTriggerAGroup() {
        assertThat(expand("Was ist ein Herz-Kreislauf-Stillstand?")).isEmpty()
        assertThat(expand("Wie prüfe ich den Kreislauf?")).containsExactly(whole("Circulation"))
    }

    @Test
    fun aWordWithoutGroupBringsNothing() {
        assertThat(expand("Wie groß ist der Guedeltubus?")).isEmpty()
    }

    @Test
    fun aGroupBringsAtMostAFewWordsTheFirstOnesFirst() {
        val expanded = expand("Hirnschlag")

        assertThat(expanded).hasSize(SearchSynonyms.MAX_EXPANSIONS)
        assertThat(expanded.first()).isEqualTo(whole("Schlaganfall"))
    }

    @Test
    fun aGroupMatchedTwiceBringsItsWordsOnce() {
        assertThat(expand("Reanimation, also HLW")).containsExactly(whole("Herz-Lungen-Wiederbelebung"))
    }

    @Test
    fun oneWayWordsOnlyLeadToTheWordsBeforeTheArrow() {
        assertThat(expand("Was tun bei einem Wespenstich?")).containsExactly(whole("Insektenstich"))
        assertThat(expand("Was tun bei einem Insektenstich?")).isEmpty()
    }

    @Test
    fun theQueryKeepsItsOwnTermsAndAddsFewExpansions() {
        val question =
            "Wann Reanimation, wann Halskrause, wann Stroke, wann Wespenstich, wann Circulation, " +
                (1..40).joinToString(" ") { "wort$it" }
        val card = "Kartenbegriff Guedeltubus"
        val query = synonyms.weighted(listOf(question to 1.0, card to 0.3))
        val own = GermanTerms.weighted(listOf(question to 1.0, card to 0.3))

        assertThat(query.keys).containsAtLeastElementsIn(own.keys)
        assertThat(query.size - own.size).isAtMost(SearchSynonyms.MAX_EXPANSION_TERMS)
        assertThat(query.filterKeys { it !in own }.values.toSet()).containsExactly(SearchSynonyms.EXPANSION_WEIGHT)
    }

    @Test
    fun theCardKeepsItsTermsNextToALongQuestionWithManySynonyms() {
        val question = "Reanimation, Halskrause, Stroke, Wespenstich und Circulation bei einem bewusstlosen Badegast im Freibad heute"
        val query = synonyms.weighted(listOf(question to 1.0, "Guedeltubus Größe Mundwinkel Ohrläppchen" to 0.3))

        GermanTerms.terms("Guedeltubus Größe Mundwinkel Ohrläppchen").forEach { assertThat(query).containsKey(it) }
    }

    @Test
    fun aGroupNeedsTwoWordsAndAWordBelongsToOneGroup() {
        assertThrows(IllegalArgumentException::class.java) { SearchSynonyms.parse("Schlaganfall") }
        assertThrows(IllegalArgumentException::class.java) { SearchSynonyms.parse("HLW, Reanimation\nCPR, Reanimation") }
        assertThrows(IllegalArgumentException::class.java) { SearchSynonyms.parse("HLW, der") }
        assertThrows(IllegalArgumentException::class.java) { SearchSynonyms.parse("<- Wespenstich") }
        assertThrows(IllegalArgumentException::class.java) { SearchSynonyms.parse("Insektenstich <- Insektenstich") }
    }

    @Test
    fun theBundledListLoadsAndCoversTheCommonAbbreviations() {
        val bundled = SearchSynonyms.DEFAULT

        assertThat(bundled.size).isAtLeast(25)
        val pairs = listOf("Reanimation" to "Herz-Lungen-Wiederbelebung", "Oropharyngealtubus" to "Guedeltubus", "RR" to "Blutdruck")
        pairs.forEach { (asked, inHandbook) -> assertThat(bundled.expansions(asked)).contains(whole(inHandbook)) }
    }
}
