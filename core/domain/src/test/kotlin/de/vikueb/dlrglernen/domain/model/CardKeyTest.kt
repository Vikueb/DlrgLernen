package de.vikueb.dlrglernen.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CardKeyTest {
    @Test
    fun normalizesCaseWhitespaceAndPunctuation() {
        assertThat(CardKey.normalize("  Was ist\tein   AED?! ")).isEqualTo("was ist ein aed")
        assertThat(CardKey.normalize("Über-Druck (HWS)")).isEqualTo("über druck hws")
    }

    @Test
    fun punctuationSeparatesTokens() {
        assertThat(CardKey.normalize("1,5 Liter")).isNotEqualTo(CardKey.normalize("15 Liter"))
    }

    @Test
    fun appliesCompatibilityNormalizationAndDropsFormatCharacters() {
        assertThat(CardKey.normalize("ＡＥＤ​-Gerät")).isEqualTo(CardKey.normalize("AED Gerät"))
        assertThat(CardKey.normalize("Ü")).isEqualTo(CardKey.normalize("Ü"))
    }

    @Test
    fun keyOfCardUsesItsQuestion() {
        val card = Card(CardId("1"), QuestionAnswer("Was ist ein AED?", "a"), Provenance.AUTHOR)
        assertThat(CardKey.of(card)).isEqualTo(CardKey.of(card.copy(id = CardId("2"), content = QuestionAnswer("was ist ein aed", "b"))))
    }
}
