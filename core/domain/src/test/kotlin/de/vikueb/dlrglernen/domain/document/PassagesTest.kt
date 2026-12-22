package de.vikueb.dlrglernen.domain.document

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PassagesTest {
    @Test
    fun passagesNeverCrossAPageBoundary() {
        val passages = splitPassages(listOf(SourcePage(0, "1", "Erste Seite."), SourcePage(1, "2", "Zweite Seite.")))

        assertThat(passages)
            .containsExactly(
                PassageDraft(0, 0, "1", "Erste Seite."),
                PassageDraft(1, 1, "2", "Zweite Seite."),
            ).inOrder()
    }

    @Test
    fun aLongPageIsSplitIntoShortPassagesAtSentenceEnds() {
        val sentence = "Der Patient wird in die stabile Seitenlage gebracht. "
        val passages = splitPassages(listOf(SourcePage(4, null, sentence.repeat(10))), maxChars = 120)

        assertThat(passages.map { it.text.length }.all { it <= 120 }).isTrue()
        assertThat(passages.map { it.ordinal }).isEqualTo(passages.indices.toList())
        assertThat(passages.all { it.text.endsWith("gebracht.") }).isTrue()
        assertThat(passages.all { it.pageIndex == 4 }).isTrue()
    }

    @Test
    fun ligaturesSplitByThePdfTextAreJoined() {
        val text = "Wasser zurückfl ießen, Schutzrefl exe und Defi brillation"

        assertThat(splitPassages(listOf(SourcePage(0, null, text)), pdf = true).single().text)
            .isEqualTo("Wasser zurückfließen, Schutzreflexe und Defibrillation")
        // Typed text keeps its spaces: "auf ein Blatt" must not become "aufein".
        assertThat(splitPassages(listOf(SourcePage(null, null, "Schreib es auf ein Blatt"))).single().text)
            .isEqualTo("Schreib es auf ein Blatt")
    }

    @Test
    fun aHyphenBeforeAConjunctionStays() {
        val passages =
            splitPassages(listOf(SourcePage(0, null, "Ein-\nund Ausatmung, Vor-\noder Nachteil, Kinder-\nbis Erwachsenengrößen")))

        assertThat(passages.single().text).isEqualTo("Ein- und Ausatmung, Vor- oder Nachteil, Kinder- bis Erwachsenengrößen")
    }

    @Test
    fun longLinesAreNoPageNumbers() {
        val long = "x".repeat(200) + " 7"

        assertThat(printedPageLabels(listOf("1\nText", "2\nText", "$long\nText", "4\nText"))).containsExactly("1", "2", null, "4").inOrder()
    }

    @Test
    fun wordsHyphenatedAtALineEndAreJoined() {
        val passages = splitPassages(listOf(SourcePage(0, null, "Herz-Lungen-Wieder-\nbelebung und Herz-\nLungen")))

        assertThat(passages.single().text).isEqualTo("Herz-Lungen-Wiederbelebung und Herz-Lungen")
    }

    @Test
    fun whitespaceAndInvisibleCharactersAreCleanedAndBlankPagesSkipped() {
        val passages =
            splitPassages(
                listOf(
                    SourcePage(0, null, "  \n\u200B \n"),
                    SourcePage(1, null, "Zeile   eins\u202E\n\n\n\nZeile\tzwei  "),
                ),
            )

        assertThat(passages).containsExactly(PassageDraft(0, 1, null, "Zeile eins\n\nZeile zwei"))
    }

    @Test
    fun textWithoutPagesGetsNoPageIndex() {
        val passages = splitPassages(listOf(SourcePage(null, null, "Absatz eins.\n\nAbsatz zwei.")))

        assertThat(passages.single().pageIndex).isNull()
    }

    @Test
    fun thePrintedPageNumberStandsAloneOrBesideTheRunningHeadInTheFirstOrLastLines() {
        val pages =
            listOf(
                "Sanitätsausbildung A\n1\nText",
                "2 Sanitätsausbildung A\nText",
                "Sanitätsausbildung A 3\nText",
                "Überschrift\nText\nmehr Text\nnoch mehr\n  4  \n",
            )

        assertThat(printedPageLabels(pages)).containsExactly("1", "2", "3", "4").inOrder()
    }

    @Test
    fun numbersInsideThePageAreNoPageNumbers() {
        val pages = listOf("1\nText", "2\nText", "Titel\nzweite\ndritte\n7\nfünfte\nsechste\nsiebte\nachte", "123456\nText", "0\nText")

        assertThat(printedPageLabels(pages)).containsExactly("1", "2", null, null, null).inOrder()
    }

    @Test
    fun aPageNumberThatBreaksTheDocumentsNumberingIsAFigureLabel() {
        val pages = listOf("Titel", "Text\n2", "3\nText", "Bild\n12\nText", "5\nText", "Notizen")

        assertThat(printedPageLabels(pages)).containsExactly(null, "2", "3", null, "5", null).inOrder()
    }

    @Test
    fun numberingWithAnOffsetIsKept() {
        assertThat(printedPageLabels(listOf("Deckblatt", "1\nText", "Text\n2", "Text\n3"))).containsExactly(null, "1", "2", "3").inOrder()
    }

    @Test
    fun withoutAConsistentNumberingNoPageGetsALabel() {
        assertThat(printedPageLabels(listOf("7\nText", "Text\n1", "40\nText"))).containsExactly(null, null, null).inOrder()
        assertThat(printedPageLabels(emptyList())).isEmpty()
    }

    @Test
    fun citationsNameThePrintedPageThePdfPageOrTheSection() {
        assertThat(passage(pageIndex = 31, pageLabel = "32").citation).isEqualTo("S. 32")
        assertThat(passage(pageIndex = 4, pageLabel = null).citation).isEqualTo("PDF-S. 5")
        assertThat(passage(pageIndex = null, pageLabel = null, ordinal = 2).citation).isEqualTo("Abschnitt 3")
    }

    @Test
    fun aReferenceKeepsTheCitationAndAShortExcerpt() {
        val long = passage(id = 3, pageIndex = 31, pageLabel = "32", text = "Wort ".repeat(100), documentName = "San A")

        val ref = PassageRef.of(long)

        assertThat(ref.passageId).isEqualTo(3)
        assertThat(ref.citation).isEqualTo("S. 32")
        assertThat(ref.documentName).isEqualTo("San A")
        assertThat(ref.excerpt.length).isAtMost(MAX_EXCERPT_CHARS)
        assertThat(ref.excerpt).endsWith("Wort …")
        assertThat(PassageRef.of(passage(text = "Kurz\nund gut")).excerpt).isEqualTo("Kurz und gut")
    }

    @Test
    fun theAnchorIsThePageOfTheCardsSource() {
        assertThat(anchorPage("Kapitel 1 – DLRG, S. 5")).isEqualTo("5")
        assertThat(anchorPage("S.12f.")).isEqualTo("12")
        assertThat(anchorPage("Seite 7")).isEqualTo("7")
        assertThat(anchorPage("ERC 2025")).isNull()
        assertThat(anchorPage(null)).isNull()
    }
}

internal fun passage(
    id: Long = 1,
    pageIndex: Int? = 0,
    pageLabel: String? = null,
    ordinal: Int = 0,
    text: String = "Text",
    documentId: Long = 1,
    documentName: String = "Unterlage",
) = SourcePassage(id, documentId, documentName, ordinal, pageIndex, pageLabel, text)
