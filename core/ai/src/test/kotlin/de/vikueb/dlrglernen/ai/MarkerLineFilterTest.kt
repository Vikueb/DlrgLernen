package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MarkerLineFilterTest {
    private fun filter(vararg pieces: String): String {
        val filter = MarkerLineFilter()
        return pieces.joinToString("") { filter.accept(it) } + filter.finish()
    }

    @Test
    fun ordinaryTextPassesAtOnce() {
        val filter = MarkerLineFilter()

        assertThat(filter.accept("Drücke 30-mal")).isEqualTo("Drücke 30-mal")
        assertThat(filter.accept(", dann beatme.\n")).isEqualTo(", dann beatme.\n")
        assertThat(filter.finish()).isEmpty()
    }

    @Test
    fun markerLinesAreDroppedEvenWhenSplitAcrossPieces() {
        assertThat(filter("Satz.\n", ":", "::abw", "eichung\n", "Inhalt\n", ":", "::\n", "Ende")).isEqualTo("Satz.\nInhalt\nEnde")
    }

    @Test
    fun aLineThatOnlyLooksLikeAMarkerAtFirstIsKept() {
        assertThat(filter(":", "-) gut\n")).isEqualTo(":-) gut\n")
        assertThat(filter("  :")).isEqualTo("  :")
    }

    @Test
    fun aMarkerAtTheEndIsDropped() {
        assertThat(filter("Ende\n:::")).isEqualTo("Ende\n")
        assertThat(filter("Ende\n  :::abweichung\n")).isEqualTo("Ende\n")
    }
}
