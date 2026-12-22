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

            stabile Seitenlage, NTP-Lage
            Schlaganfall, Apoplex, Stroke, Hirninfarkt, Insult, Hirnschlag
            """.trimIndent(),
        )

    private fun expand(text: String) = synonyms.expansions(GermanTerms.terms(text))

    @Test
    fun aTermBringsTheOtherWordsOfItsGroupStemmedLikeTheIndex() {
        assertThat(expand("Wie geht eine Reanimation?"))
            .containsExactly(GermanTerms.terms("Herz-Lungen-Wiederbelebung"), GermanTerms.terms("HLW"))
            .inOrder()
    }

    @Test
    fun inflectedFormsMatchToo() {
        assertThat(expand("Reanimationen")).isNotEmpty()
    }

    @Test
    fun aPhraseOnlyMatchesAsAWhole() {
        assertThat(expand("Wann die stabile Seitenlage?")).containsExactly(GermanTerms.terms("NTP-Lage"))
        assertThat(expand("Wann die Seitenlage?")).isEmpty()
        assertThat(expand("stabile Lage auf der Seite")).isEmpty()
        assertThat(expand("Was ist die NTP-Lage?")).containsExactly(GermanTerms.terms("stabile Seitenlage"))
    }

    @Test
    fun aTermWithoutGroupBringsNothing() {
        assertThat(expand("Wie groß ist der Guedeltubus?")).isEmpty()
    }

    @Test
    fun aGroupBringsAtMostAFewWordsTheFirstOnesFirst() {
        val expanded = expand("Hirnschlag")

        assertThat(expanded).hasSize(SearchSynonyms.MAX_EXPANSIONS)
        assertThat(expanded.first()).isEqualTo(GermanTerms.terms("Schlaganfall"))
    }

    @Test
    fun aGroupMatchedTwiceBringsItsWordsOnce() {
        assertThat(expand("Reanimation, also HLW")).containsExactly(GermanTerms.terms("Herz-Lungen-Wiederbelebung"))
    }

    @Test
    fun aGroupNeedsTwoWordsAndAWordBelongsToOneGroup() {
        assertThrows(IllegalArgumentException::class.java) { SearchSynonyms.parse("Schlaganfall") }
        assertThrows(IllegalArgumentException::class.java) { SearchSynonyms.parse("HLW, Reanimation\nCPR, Reanimation") }
        assertThrows(IllegalArgumentException::class.java) { SearchSynonyms.parse("HLW, der") }
    }

    @Test
    fun theBundledListLoadsAndCoversTheCommonAbbreviations() {
        val bundled = SearchSynonyms.DEFAULT

        assertThat(bundled.size).isAtLeast(30)
        val pairs = listOf("Reanimation" to "Herz-Lungen-Wiederbelebung", "Oropharyngealtubus" to "Guedeltubus", "RR" to "Blutdruck")
        pairs.forEach { (asked, inHandbook) ->
            assertThat(bundled.expansions(GermanTerms.terms(asked))).contains(GermanTerms.terms(inHandbook))
        }
    }
}
