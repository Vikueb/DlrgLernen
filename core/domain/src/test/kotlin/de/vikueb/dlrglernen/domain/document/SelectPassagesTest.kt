package de.vikueb.dlrglernen.domain.document

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import org.junit.Test

class SelectPassagesTest {
    private val pages =
        listOf(
            "Die stabile Seitenlage wird bei Bewusstlosigkeit mit normaler Atmung angewendet.",
            "Der Guedeltubus verhindert das Zurückfallen der Zunge. Die Größe richtet sich nach dem Abstand Mundwinkel–Ohrläppchen.",
            "Bei der Hyperventilation atmet der Patient zu schnell und zu tief.",
            "Das Tourniquet wird nur bei lebensbedrohlichen Blutungen angelegt.",
            "Zecken werden mit einer Zeckenkarte entfernt.",
            "Bei Unterkühlung wird der Patient vorsichtig bewegt und gewärmt.",
            "Die Herz-Lungen-Wiederbelebung erfolgt im Verhältnis 30:2.",
        ).mapIndexed {
            index,
            text,
            ->
            passage(id = index + 1L, pageIndex = index, pageLabel = "${index + 10}", ordinal = index, text = text)
        }
    private val index = Bm25Index(pages)

    @Test
    fun theBestMatchingPassageComesFirst() {
        val ranked = index.rank(GermanTerms.weighted(listOf("Wie groß muss der Guedeltubus sein?" to 1.0)))

        assertThat(ranked.first().passage.pageLabel).isEqualTo("11")
    }

    @Test
    fun rareTermsWeighMoreThanCommonOnes() {
        val common = (1..5).map { passage(id = it.toLong(), ordinal = it, text = "Patient Patient Atmung") }
        val rare = passage(id = 9, ordinal = 9, text = "Patient Guedeltubus")
        val ranked = Bm25Index(common + rare).rank(GermanTerms.weighted(listOf("Patient Guedeltubus" to 1.0)))

        assertThat(ranked.first().passage.id).isEqualTo(9)
    }

    @Test
    fun selectionFindsThePassageOfTheQuestion() {
        val selected = selectPassages(index, PassageQuery("Was steht zur Hyperventilation in der Unterlage?"))

        assertThat(selected.map { it.pageLabel }).containsExactly("12")
    }

    @Test
    fun aQuestionInOtherWordsFindsThePassageThroughSynonyms() {
        val synonyms = SearchSynonyms.parse("Herz-Lungen-Wiederbelebung, Reanimation")

        assertThat(selectPassages(index, PassageQuery("Wie geht eine Reanimation?"), synonyms = synonyms).map { it.pageLabel })
            .containsExactly("16")
        assertThat(selectPassages(index, PassageQuery("Wie geht eine Reanimation?"), synonyms = SearchSynonyms.NONE)).isEmpty()
    }

    @Test
    fun theUsersOwnWordWeighsMoreThanItsSynonym() {
        val synonyms = SearchSynonyms.parse("Unterkühlung, Hypothermie")
        val both =
            Bm25Index(
                listOf(
                    passage(id = 1, ordinal = 1, text = "Unterkühlung: den Patienten vorsichtig bewegen."),
                    passage(id = 2, ordinal = 2, text = "Hypothermie: den Patienten vorsichtig bewegen."),
                ),
            )
        val query = synonyms.weighted(listOf("Hypothermie?" to 1.0))

        assertThat(query.getValue(GermanTerms.stem("hypothermie"))).isEqualTo(1.0)
        assertThat(query.getValue(GermanTerms.stem("unterkuhlung"))).isEqualTo(SearchSynonyms.EXPANSION_WEIGHT)
        assertThat(both.rank(query).map { it.passage.id }).containsExactly(2L, 1L).inOrder()
    }

    @Test
    fun aQuestionWithoutMatchFindsNothing() {
        assertThat(selectPassages(index, PassageQuery("Danke schön!"))).isEmpty()
        assertThat(selectPassages(index, PassageQuery("Wie funktioniert ein Vergaser?"))).isEmpty()
    }

    @Test
    fun theAnchorPageIsAddedForAVagueQuestionAboutTheCard() {
        val selected =
            selectPassages(
                index,
                PassageQuery("Was steht dazu noch in der Unterlage?", card = "Wie entfernst du Zecken?", anchor = "Kapitel 3, S. 14"),
            )

        assertThat(selected.map { it.pageLabel }).containsExactly("14")
    }

    @Test
    fun anAnchorPageWithoutAnyTermOfQuestionOrCardIsNotPulledIn() {
        val notes = passage(id = 99, documentId = 2, pageIndex = 0, pageLabel = "14", ordinal = 0, text = "Einkaufsliste: Brot, Milch.")
        val twoDocuments = Bm25Index(pages + notes)

        val selected =
            selectPassages(
                twoDocuments,
                PassageQuery("Was steht dazu noch in der Unterlage?", card = "Wie entfernst du Zecken?", anchor = "S. 14"),
            )

        assertThat(selected.map { it.id }).containsExactly(5L)
        assertThat(selectPassages(index, PassageQuery("Was steht dazu noch?", anchor = "S. 14"))).isEmpty()
    }

    @Test
    fun theAnchorComesInAdditionToTheBestPassages() {
        val selected =
            selectPassages(
                index,
                PassageQuery(
                    "Tourniquet, Zecken, Guedeltubus, Hyperventilation, Unterkühlung und Seitenlage?",
                    card = "Wie läuft die Wiederbelebung?",
                    anchor = "S. 16",
                ),
            )

        assertThat(selected).hasSize(PassageBudget().maxPassages + 1)
        assertThat(selected.map { it.pageLabel }).contains("16")
    }

    @Test
    fun theCardHelpsAShortQuestion() {
        val selected =
            selectPassages(
                index,
                PassageQuery("Und warum?", card = "Wann wendet man die stabile Seitenlage an? Bei Bewusstlosigkeit mit normaler Atmung."),
            )

        assertThat(selected.map { it.pageLabel }).containsExactly("10")
    }

    @Test
    fun aShortFollowUpUsesThePreviousQuestion() {
        val selected = selectPassages(index, PassageQuery("Und bei Kindern?", previousQuestion = "Wie entfernt man Zecken?"))

        assertThat(selected.map { it.pageLabel }).containsExactly("14")
    }

    @Test
    fun theSelectionIsInDocumentOrder() {
        val selected = selectPassages(index, PassageQuery("Tourniquet oder Guedeltubus?"))

        assertThat(selected.map { it.ordinal }).isInOrder()
        assertThat(selected).hasSize(2)
    }

    @Test
    fun theBudgetIsNeverExceeded() {
        val long = (0 until 20).map { passage(id = it.toLong(), ordinal = it, pageIndex = it, text = "Seitenlage ".repeat(100 + it)) }
        val budget = PassageBudget(maxPassages = 4, maxChars = 2_500)
        val selected = selectPassages(Bm25Index(long), PassageQuery("Seitenlage", anchor = "S. 20"), budget)

        assertThat(selected.sumOf { it.text.length }).isAtMost(2_500)
        assertThat(selected.size).isAtMost(5)
    }

    @Test
    fun anEmptyIndexFindsNothing() {
        assertThat(selectPassages(Bm25Index(emptyList()), PassageQuery("Seitenlage", anchor = "S. 1"))).isEmpty()
    }

    @Test
    fun theQueryIsLimitedToTheStrongestTerms() {
        val many = (1..50).joinToString(" ") { "wort$it" }
        val weighted = GermanTerms.weighted(listOf("Seitenlage" to 0.3, many to 1.0))

        assertThat(weighted).hasSize(MAX_QUERY_TERMS)
        assertThat(weighted).doesNotContainKey("seitenlag")
    }

    @Test
    fun aQuestionAboutACardSearchesWithItsTextAndSourcePage() {
        val qa = Card(CardId("qa"), QuestionAnswer("Wie groß?", "Mund bis Ohr"), Provenance.AUTHOR, sourceReference = "San A, S. 22")
        val mc = Card(CardId("mc"), MultipleChoice("Was zuerst?", listOf("Notruf", "Essen"), setOf(0), "Weil."), Provenance.AUTHOR)

        assertThat(
            passageQuery(qa, "Und Kinder?", "Wie groß?"),
        ).isEqualTo(PassageQuery("Und Kinder?", "Wie groß?\nMund bis Ohr", "Wie groß?", "San A, S. 22"))
        assertThat(passageQuery(mc, "Warum?", null).card).isEqualTo("Was zuerst?\nNotruf\nEssen\nWeil.")
    }
}
