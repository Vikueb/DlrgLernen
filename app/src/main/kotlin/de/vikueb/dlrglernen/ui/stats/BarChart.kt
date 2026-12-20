package de.vikueb.dlrglernen.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.ui.theme.Spacing

private val BAR_AREA_HEIGHT = 120.dp
private val LABEL_GAP = 4.dp
private const val BAR_SHARE = 0.6f

/**
 * Vertical bars for [values] (oldest left), the maximum as y label and [labels] (null = none) below the bars. Read
 * by TalkBack as one node with [description] instead of the drawing.
 */
@Composable
fun BarChart(
    values: List<Int>,
    labels: List<String?>,
    description: String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val barColor = MaterialTheme.colorScheme.primary
    val axisColor = MaterialTheme.colorScheme.outline
    val max = values.maxOrNull() ?: 0
    // The height grows with the font scale: labels are text.
    val labelHeight =
        with(LocalDensity.current) {
            measurer
                .measure("0", labelStyle)
                .size.height
                .toDp()
        }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(BAR_AREA_HEIGHT + labelHeight + LABEL_GAP)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val maxText = measurer.measure(max.toString(), labelStyle)
        drawText(maxText, topLeft = Offset.Zero)
        val left = maxText.size.width + Spacing.s.toPx()
        val top = maxText.size.height / 2f
        val bottom = size.height - labelHeight.toPx() - LABEL_GAP.toPx()
        drawLine(axisColor, Offset(left, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
        val slot = (size.width - left) / values.size
        val barWidth = slot * BAR_SHARE
        values.forEachIndexed { index, value ->
            val center = left + slot * index + slot / 2
            if (max > 0 && value > 0) {
                val height = (bottom - top) * value / max
                drawRoundRect(
                    barColor,
                    topLeft = Offset(center - barWidth / 2, bottom - height),
                    size = Size(barWidth, height),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
            labels[index]?.let {
                val text = measurer.measure(it, labelStyle)
                val x = (center - text.size.width / 2f).coerceIn(left, size.width - text.size.width)
                drawText(text, topLeft = Offset(x, bottom + LABEL_GAP.toPx()))
            }
        }
    }
}
