package de.vikueb.dlrglernen.domain.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AnswerSegment.Deviation
import de.vikueb.dlrglernen.domain.ai.AnswerSegment.Text
import org.junit.Test

class GuidelineDeviationsTest {
    @Test
    fun plainAnswerIsOneTextSegment() {
        assertThat(
            splitGuidelineDeviations("Drücke 30-mal.\n\nDann 2-mal beatmen."),
        ).containsExactly(Text("Drücke 30-mal.\n\nDann 2-mal beatmen."))
    }

    @Test
    fun splitsDeviationBlocksFromTheText() {
        val answer = "Im Lehrgang gilt 15:2.\n:::abweichung\nNach ERC 2025 gilt 30:2.\n:::\nBleib beim Material."

        assertThat(splitGuidelineDeviations(answer))
            .containsExactly(Text("Im Lehrgang gilt 15:2."), Deviation("Nach ERC 2025 gilt 30:2."), Text("Bleib beim Material."))
            .inOrder()
    }

    @Test
    fun markersMayHaveSurroundingSpacesAndEndTheAnswer() {
        assertThat(splitGuidelineDeviations("  :::abweichung  \nA\nB\n  :::  ")).containsExactly(Deviation("A\nB"))
    }

    @Test
    fun anUnclosedBlockRunsToTheEnd() {
        assertThat(splitGuidelineDeviations("Text\n:::abweichung\nNoch im Strea"))
            .containsExactly(Text("Text"), Deviation("Noch im Strea"))
            .inOrder()
    }

    @Test
    fun dropsEmptyBlocksAndBlankText() {
        assertThat(splitGuidelineDeviations("\n:::abweichung\n \n:::\n\n")).isEmpty()
    }

    @Test
    fun aClosingMarkerOutsideABlockAndNestedOpeningsStayText() {
        assertThat(splitGuidelineDeviations(":::\n:::abweichung\n:::abweichung\n:::"))
            .containsExactly(Text(":::"), Deviation(":::abweichung"))
            .inOrder()
    }

    @Test
    fun markerInsideALineIsNoMarker() {
        assertThat(splitGuidelineDeviations("Siehe :::abweichung hier")).containsExactly(Text("Siehe :::abweichung hier"))
    }
}
