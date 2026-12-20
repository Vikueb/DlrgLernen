package de.vikueb.dlrglernen.domain.browse

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardContent
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import org.junit.Test
import java.util.Locale

class CardFilterTest {
    private fun card(
        content: CardContent = QuestionAnswer("Was tun?", "Atemspende geben"),
        tags: List<String> = emptyList(),
        flags: List<ContentFlag> = emptyList(),
    ) = Card(CardId("c"), content, Provenance.AUTHOR, tags = tags, contentFlags = flags)

    private val flag = ContentFlag(ContentFlag.Severity.INFO, "Neu", Provenance.AUTHOR)

    @Test
    fun emptyFilterMatchesEverythingAndIsInactive() {
        assertThat(CardFilter().matches(card())).isTrue()
        assertThat(CardFilter().isActive).isFalse()
        assertThat(CardFilter(query = "  ").isActive).isFalse()
    }

    @Test
    fun queryMatchesCaseInsensitiveSubstringsOfTheAnswer() {
        assertThat(CardFilter("atemspende").matches(card())).isTrue()
        assertThat(CardFilter("ATEMSP").matches(card())).isTrue()
        assertThat(CardFilter("atemspende").matches(card(QuestionAnswer("Was tun?", "Herzdruckmassage")))).isFalse()
    }

    @Test
    fun queryIgnoresSurroundingWhitespace() {
        assertThat(CardFilter(" was tun ").matches(card())).isTrue()
    }

    @Test
    fun queryAndCardTextAreNormalizedLikeCardKeys() {
        val hws = card(QuestionAnswer("Wann HWS-Immobili\u00ADsation?", "Bei Verdacht auf Wirbels\u00E4ulenverletzung"))
        assertThat(CardFilter("hws immobilisation").matches(hws)).isTrue()
        assertThat(CardFilter("HWS-Immobilisation").matches(hws)).isTrue()
        assertThat(CardFilter("wirbelsa\u0308ule").matches(hws)).isTrue()
        assertThat(CardFilter("ﬁ").matches(card(QuestionAnswer("Was tun?", "fixieren")))).isTrue()
        assertThat(CardFilter("immobilisation bei").matches(hws)).isFalse()
        assertThat(CardFilter(" - ").isActive).isFalse()
    }

    @Test
    fun searchableCardMatchesLikeTheCard() {
        val indexed = SearchableCard(card(tags = listOf("Atmung")))
        assertThat(CardFilter("atmung").matches(indexed)).isTrue()
        assertThat(CardFilter("xyz").matches(indexed)).isFalse()
        assertThat(indexed.card).isEqualTo(card(tags = listOf("Atmung")))
    }

    @Test
    fun queryIsLocaleIndependent() {
        // A Turkish default locale would lower-case "I" to a dotless ı.
        val default = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("tr"))
        try {
            assertThat(CardFilter("bewusstlosigkeit").matches(card(QuestionAnswer("BEWUSSTLOSIGKEIT?", "Ja")))).isTrue()
        } finally {
            Locale.setDefault(default)
        }
    }

    @Test
    fun querySearchesQuestionOptionsExplanationAndTags() {
        val mc = MultipleChoice("Notruf?", listOf("110", "112"), setOf(1), explanation = "Europaweit gültig")
        assertThat(CardFilter("notruf").matches(card(mc))).isTrue()
        assertThat(CardFilter("112").matches(card(mc))).isTrue()
        assertThat(CardFilter("europaweit").matches(card(mc))).isTrue()
        assertThat(CardFilter("wiederbelebung").matches(card(tags = listOf("Wiederbelebung")))).isTrue()
        assertThat(CardFilter("xyz").matches(card(mc, listOf("Wiederbelebung")))).isFalse()
    }

    @Test
    fun flaggedOnlyKeepsCardsWithAFlag() {
        assertThat(CardFilter(flaggedOnly = true).matches(card(flags = listOf(flag)))).isTrue()
        assertThat(CardFilter(flaggedOnly = true).matches(card())).isFalse()
        assertThat(CardFilter(flaggedOnly = true).isActive).isTrue()
    }

    @Test
    fun severalTagsMatchAnyOfThem() {
        val filter = CardFilter(tags = setOf("HLW", "Schock"))
        assertThat(filter.matches(card(tags = listOf("HLW")))).isTrue()
        assertThat(filter.matches(card(tags = listOf("Schock", "Blutung")))).isTrue()
        assertThat(filter.matches(card(tags = listOf("Blutung")))).isFalse()
        assertThat(filter.isActive).isTrue()
    }

    @Test
    fun tagsFlagAndQueryAreCombinedWithAnd() {
        val filter = CardFilter("atemspende", flaggedOnly = true, tags = setOf("HLW"))
        assertThat(filter.matches(card(tags = listOf("HLW"), flags = listOf(flag)))).isTrue()
        assertThat(filter.matches(card(tags = listOf("HLW")))).isFalse()
        assertThat(filter.matches(card(flags = listOf(flag)))).isFalse()
        assertThat(filter.matches(card(QuestionAnswer("Was tun?", "Lagerung"), listOf("HLW"), listOf(flag)))).isFalse()
    }

    @Test
    fun tagsOfCardsAreCollectedDistinctAndSortedGerman() {
        val cards = listOf(card(tags = listOf("Übelkeit", "HLW")), card(tags = listOf("Atmung", "HLW")), card(tags = listOf("Zecke")))
        assertThat(tagsOf(cards)).containsExactly("Atmung", "HLW", "Übelkeit", "Zecke").inOrder()
    }
}
