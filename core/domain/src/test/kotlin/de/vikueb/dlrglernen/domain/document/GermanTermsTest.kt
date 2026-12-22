package de.vikueb.dlrglernen.domain.document

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

class GermanTermsTest {
    @Test
    fun foldsCaseUmlautsAndSharpS() {
        assertThat(GermanTerms.fold("ÄRZTIN Größe Übung")).isEqualTo("arztin grosse ubung")
    }

    @Test
    fun stemsLikeCistem() {
        mapOf(
            "Speicherbehältern" to "speicherbehal",
            "Seitenlage" to "seitenlag",
            "Seitenlagen" to "seitenlag",
            "stabile" to "stabil",
            "Gefahren" to "fahr",
            "Gefahr" to "fahr",
            "Wunden" to "wund",
            "Verbände" to "verba",
            "Verband" to "verba",
            "Zecken" to "zeck",
            "Flüsse" to "fluss",
            "Fluss" to "fluss",
            "Schnee" to "schnee",
            "Bewusstlosigkeit" to "bewusstlosigkei",
            "gehen" to "geh",
        ).forEach { (word, stem) -> assertWithMessage(word).that(GermanTerms.stem(GermanTerms.fold(word))).isEqualTo(stem) }
    }

    @Test
    fun shortWordsAreNotStemmed() {
        assertThat(GermanTerms.stem("aed")).isEqualTo("aed")
        assertThat(GermanTerms.stem("")).isEmpty()
    }

    @Test
    fun termsLeaveOutStopwordsAndPunctuation() {
        assertThat(GermanTerms.terms("Was steht in der Unterlage zur stabilen Seitenlage?"))
            .containsExactly("stabil", "seitenlag")
            .inOrder()
    }

    @Test
    fun hyphenatedCompoundsCountAsWholeAndAsParts() {
        assertThat(GermanTerms.terms("Herz-Lungen-Wiederbelebung"))
            .containsExactly("herzlungenwiederbelebung", "herz", "lung", "wiederbelebung")
            .inOrder()
    }

    @Test
    fun numbersAreKeptAndSingleLettersDropped() {
        assertThat(GermanTerms.terms("Notruf 112, Verhältnis 30:2 – a")).containsExactly("notruf", "112", "verhaltni", "30", "2").inOrder()
    }

    @Test
    fun abbreviationsStayFindable() {
        assertThat(GermanTerms.terms("HWS und AED")).containsExactly("hws", "aed").inOrder()
    }

    @Test
    fun emptyAndSymbolOnlyTextHasNoTerms() {
        assertThat(GermanTerms.terms("")).isEmpty()
        assertThat(GermanTerms.terms("… – ??? ---")).isEmpty()
    }
}
