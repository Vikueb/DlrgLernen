package de.vikueb.dlrglernen.ui.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class BarChartTest {
    @Test
    fun labelsAreCenteredAndClampedToTheChart() {
        val x = labelPositions(centers = listOf(5f, 50f, 98f), widths = listOf(10f, 10f, 10f), left = 2f, right = 100f, gap = 4f)
        assertThat(x).containsExactly(2f, 45f, 90f).inOrder()
    }

    @Test
    fun aLabelThatWouldOverlapThePreviousOneIsSkipped() {
        val x = labelPositions(centers = listOf(10f, 30f, 50f), widths = listOf(30f, 30f, 30f), left = 0f, right = 100f, gap = 4f)
        // 0..30, then 15..45 overlaps (skipped), then 35..65 keeps 4 px distance to 30.
        assertThat(x).containsExactly(0f, null, 35f).inOrder()
    }

    @Test
    fun missingLabelsStayMissing() {
        assertThat(labelPositions(listOf(10f, 30f), listOf(null, 10f), left = 0f, right = 100f, gap = 4f))
            .containsExactly(null, 25f)
            .inOrder()
    }

    @Test
    fun chartNeedsOneLabelSlotPerValue() {
        assertThrows(IllegalArgumentException::class.java) { requireChartData(listOf(1, 2), listOf("a")) }
        assertThrows(IllegalArgumentException::class.java) { requireChartData(emptyList(), emptyList()) }
        requireChartData(listOf(1), listOf(null))
    }
}
