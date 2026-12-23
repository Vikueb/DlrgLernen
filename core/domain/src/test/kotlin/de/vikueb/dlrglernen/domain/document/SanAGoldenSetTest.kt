package de.vikueb.dlrglernen.domain.document

import com.google.common.truth.Truth.assertThat
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Search quality on the real San A participant handbook: its text is extracted at test time with `pdftotext`
 * (poppler), so the handbook text itself is never stored in the repository. The PDF is not in Git either (DLRG
 * copyright): it lies only on the maintainer's machine under `material/sanitaetswesen/san-a/`. Without it, or without
 * pdftotext, the test is skipped, so this search-quality gate runs only there, not on CI. Each question is one a
 * learner might ask; the search runs without the card's anchor page.
 */
class SanAGoldenSetTest {
    @Test
    fun theRightPageIsAmongTheFirstFourForMostQuestions() {
        val index = Bm25Index(handbookPassages())

        assertThat(GOLDEN_SET.size).isAtLeast(25)
        assertThat(hitRate(index, GOLDEN_SET, "golden set")).isAtLeast(0.8)
    }

    /**
     * Questions written after the BM25 tuning and never used for it. Partly contaminated since 8.6: the synonym list
     * was written knowing its misses („Rautekgriff“ is in the list, „Insektenstich“ in a group).
     */
    @Test
    fun heldOutQuestionsAreFoundToo() {
        val index = Bm25Index(handbookPassages())

        assertThat(hitRate(index, HELD_OUT, "held-out set")).isAtLeast(0.5)
    }

    /**
     * Questions in words the handbook does not use, written before the synonym list but with the same knowledge of the
     * handbook's wording: a regression check for [SearchSynonyms], not an independent measure.
     */
    @Test
    fun questionsInOtherWordsAreFoundThroughSynonyms() {
        val index = Bm25Index(handbookPassages())

        assertThat(hitRate(index, SYNONYM_REGRESSION, "synonym regression set")).isAtLeast(0.7)
    }

    private fun hitRate(
        index: Bm25Index,
        questions: List<Pair<String, Set<String>>>,
        name: String,
    ): Double {
        val misses =
            questions.filterNot { (question, pages) ->
                selectPassages(index, PassageQuery(question)).any { it.pageLabel in pages }
            }
        val hitRate = 1.0 - misses.size.toDouble() / questions.size
        println("San A $name: hit rate ${"%.0f".format(hitRate * 100)} % (${questions.size - misses.size}/${questions.size})")
        misses.forEach { println("  miss: ${it.first} (expected S. ${it.second.joinToString()})") }
        return hitRate
    }

    @Test
    fun theHandbookPagesKeepTheirPrintedNumbers() {
        val passages = handbookPassages()

        assertThat(passages.first { "Guedeltubus verhindert" in it.text }.pageLabel).isEqualTo("22")
        assertThat(passages.all { it.text.length <= MAX_PASSAGE_CHARS }).isTrue()
    }

    private fun handbookPassages(): List<SourcePassage> {
        val pdf = File(checkNotNull(System.getProperty("sanAPdf")) { "the build passes the handbook's path" })
        assumeTrue("the San A handbook is not on this machine (not in Git)", pdf.isFile)
        val text = extract(pdf)
        assumeTrue("pdftotext is not installed", text != null)
        val texts = checkNotNull(text).split('\u000C')
        val pages = texts.zip(printedPageLabels(texts)).mapIndexed { index, (page, label) -> SourcePage(index, label, page) }
        return splitPassages(pages).map { SourcePassage(it.ordinal.toLong(), 1, "San A", it.ordinal, it.pageIndex, it.pageLabel, it.text) }
    }

    /** The PDF's text with pages separated by form feeds, or null without pdftotext. */
    private fun extract(pdf: File): String? =
        try {
            val process =
                ProcessBuilder("pdftotext", "-enc", "UTF-8", pdf.absolutePath, "-")
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
            val text = process.inputStream.bufferedReader().readText()
            check(process.waitFor(1, TimeUnit.MINUTES) && process.exitValue() == 0) { "pdftotext failed" }
            text
        } catch (_: java.io.IOException) {
            null
        }

    private companion object {
        /** Questions and the printed pages that answer them (checked by hand against the handbook). */
        val GOLDEN_SET: List<Pair<String, Set<String>>> =
            listOf(
                "Welche Notrufnummer erreicht in Europa die Leitstelle?" to setOf("6"),
                "Worauf achte ich beim Materialcheck?" to setOf("8"),
                "Was mache ich, wenn ich allein mit einem bewusstlosen Patienten bin, der normal atmet?" to setOf("10"),
                "Was sind Kennzeichen eines ungestörten Bewusstseins?" to setOf("11"),
                "Wann ist eine HWS-Immobilisation nötig?" to setOf("13", "14"),
                "Wo taste ich den Puls bei Säuglingen?" to setOf("20"),
                "Wie messe ich den Blutdruck durch Abhören?" to setOf("21"),
                "Wie bestimme ich die Größe des Guedeltubus?" to setOf("22"),
                "Wie ist ein Beatmungsbeutel aufgebaut?" to setOf("23"),
                "Was ist bei der Sauerstoffinhalation zu beachten?" to setOf("26"),
                "Was ist eine Hyperventilation und was sind die Ursachen?" to setOf("28"),
                "Woran erkenne ich stilles Ertrinken?" to setOf("31"),
                "Wie funktioniert ein automatisierter externer Defibrillator?" to setOf("34", "35"),
                "Wann darf die HLW mit AED unterbrochen werden?" to setOf("36"),
                "Was tue ich bei einer schweren Atemwegsverlegung durch einen Fremdkörper?" to setOf("37", "38"),
                "Woran erkenne ich einen Herzinfarkt?" to setOf("40"),
                "Was passiert beim Schock im Kreislauf?" to setOf("41"),
                "Wie erkenne ich einen Knochenbruch?" to setOf("44", "45"),
                "Wie lege ich eine Alu-Polsterschiene an?" to setOf("46", "47"),
                "Wie finde ich die richtige Größe für den HWS-Stützkragen?" to setOf("49"),
                "Was sind Anzeichen für einen Schlaganfall?" to setOf("50"),
                "Was tue ich bei einem Krampfanfall?" to setOf("51"),
                "Was mache ich bei einer Blutzuckerentgleisung?" to setOf("52"),
                "Wie verhalte ich mich bei einer plötzlich einsetzenden Geburt?" to setOf("54"),
                "Was hilft bei Verletzungen durch Quallen?" to setOf("55"),
                "Wie entferne ich eine Zecke und welche Krankheiten überträgt sie?" to setOf("56"),
                "Welche Wundarten gibt es?" to setOf("57"),
                "Wie lege ich das Israeli Bandage am Bein an?" to setOf("59"),
                "Wann darf ich ein Tourniquet anlegen?" to setOf("62"),
                "Wie lange soll man die Hände mit Seife waschen?" to setOf("64"),
                "Wie viel Händedesinfektionsmittel nehme ich?" to setOf("65"),
                "Was sind die Ursachen eines Sonnenstichs?" to setOf("66"),
                "Welche Verbrennungsgrade gibt es?" to setOf("69"),
                "Welche Stadien der Unterkühlung gibt es?" to setOf("72"),
                "Ab welcher Temperatur treten Erfrierungen auf?" to setOf("74"),
                "Wie transportiere ich einen Patienten mit dem Rettungstuch?" to setOf("77", "78"),
                "Wie lagere ich einen Patienten auf der Krankentrage?" to setOf("80"),
            )

        /**
         * Written after the BM25 tuning (2026-12-22 review), pages checked against the handbook; never tune on these.
         * Partly contaminated by the 8.6 synonym list (see [heldOutQuestionsAreFoundToo]).
         */
        val HELD_OUT: List<Pair<String, Set<String>>> =
            listOf(
                "Wie hoch ist die normale Atemfrequenz eines Kleinkindes?" to setOf("16"),
                "Was mache ich bei einem Insektenstich im Mund?" to setOf("55"),
                "Wie versorge ich ein Amputat?" to setOf("61"),
                "Wofür nutzt man den Rautekgriff?" to setOf("75", "76"),
                "Wie kühle ich bei einem Hitzschlag?" to setOf("66", "67"),
                "Darf ich eine Verätzung mit Wasser spülen?" to setOf("57"),
                "Was sind Ursachen von Atemnot?" to setOf("27"),
            )

        /** Written 2026-12-23 before the 8.6 list, pages checked against the handbook; the handbook uses other words. */
        val SYNONYM_REGRESSION: List<Pair<String, Set<String>>> =
            listOf(
                "Wie führe ich eine Reanimation durch?" to setOf("35", "36"),
                "Wann wird ein Oropharyngealtubus eingesetzt?" to setOf("22"),
                "Welche Symptome hat ein Stroke?" to setOf("50"),
                "Wie messe ich den RR?" to setOf("20", "21"),
                "Was tue ich bei einer Hypoglykämie?" to setOf("52"),
                "Was mache ich bei Epilepsie?" to setOf("51"),
                "Was sind die Maßnahmen bei Hypothermie?" to setOf("73"),
                "Was tue ich bei einem Wespenstich im Hals?" to setOf("55"),
                "Wann lege ich eine Halskrause an?" to setOf("48", "49"),
                "Was sind Ursachen von Dyspnoe?" to setOf("27"),
                "Wie benutze ich einen Defi?" to setOf("34", "35"),
            )
    }
}
