package de.vikueb.dlrglernen.domain.merge

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import org.junit.Test

class CardKeyTest {
    @Test
    fun normalizesQuestionByCaseWhitespaceAndPunctuation() {
        assertThat(CardKey.normalize("  Was ist\tein   AED?! ")).isEqualTo("was ist ein aed")
        assertThat(CardKey.normalize("Über-Druck (HWS)")).isEqualTo("überdruck hws")
    }

    @Test
    fun explicitIdsWinWhenBothCardsHaveOne() {
        assertThat(key("1", "Frage A").matches(key("1", "Frage B"))).isTrue()
        assertThat(key("1", "Frage A").matches(key("2", "Frage A"))).isFalse()
    }

    @Test
    fun normalizedQuestionIsUsedWhenAnIdIsMissing() {
        assertThat(key(null, "Was ist ein AED?").matches(key("1", "was ist ein aed"))).isTrue()
        assertThat(key("1", "Was ist ein AED?").matches(key(null, "Was ist CPR?"))).isFalse()
    }

    private fun key(
        id: String?,
        question: String,
    ) = CardKey.of(Card(id?.let(::CardId), DeckId("d"), QuestionAnswer(question, "a")))
}
