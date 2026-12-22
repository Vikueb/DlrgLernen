package de.vikueb.dlrglernen.domain.document

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.random.Random
import kotlin.time.measureTime

class SearchSpeedTest {
    @Test
    fun aSearchInOneMebibyteOfTextTakesLessThan200Milliseconds() {
        val random = Random(42)
        val words =
            listOf("Patient", "Seitenlage", "Atmung", "Kreislauf", "Notruf", "Verband", "Wunde", "Schock") + (1..2_000).map { "wort$it" }
        val pageText = {
            buildString {
                while (length <
                    3_000
                ) {
                    append(words[random.nextInt(words.size)]).append(if (random.nextInt(12) == 0) ". " else " ")
                }
            }
        }
        val pages = (0 until 350).map { SourcePage(it, "${it + 1}", pageText()) }
        val passages =
            splitPassages(
                pages,
            ).map { SourcePassage(it.ordinal.toLong(), 1, "Groß", it.ordinal, it.pageIndex, it.pageLabel, it.text) }
        assertThat(passages.sumOf { it.text.length }).isAtLeast(1_000_000)

        val index: Bm25Index
        val build = measureTime { index = Bm25Index(passages) }
        repeat(3) { selectPassages(index, PassageQuery("Wie lagere ich einen Patienten im Schock?", "Seitenlage Atmung", anchor = "S. 3")) }
        val search =
            measureTime {
                selectPassages(
                    index,
                    PassageQuery("Wie lagere ich einen Patienten im Schock?", "Seitenlage Atmung", anchor = "S. 3"),
                )
            }
        println("1 MiB: index built in $build, search in $search")

        assertThat(search.inWholeMilliseconds).isLessThan(200)
        assertThat(build.inWholeMilliseconds).isLessThan(5_000)
    }
}
