package de.vikueb.dlrglernen.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.format.description
import de.vikueb.dlrglernen.ui.format.shortText
import de.vikueb.dlrglernen.ui.theme.Spacing

private const val LARGE_FONT_SCALE = 1.5f

// A 360 dp phone leaves 328 dp between the screen margins, enough for one row.
private val NARROW_WIDTH = 328.dp

/**
 * The four ratings with the interval each would schedule; one row, or 2×2 with large fonts or little width. All
 * buttons are disabled while not [enabled] (a rating is being saved).
 */
@Composable
fun RatingBar(
    intervals: Map<Rating, Interval>,
    enabled: Boolean,
    onRate: (Rating) -> Unit,
    modifier: Modifier = Modifier,
) = BoxWithConstraints(modifier) {
    val grid = LocalDensity.current.fontScale >= LARGE_FONT_SCALE || maxWidth < NARROW_WIDTH
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Rating.entries.chunked(if (grid) 2 else Rating.entries.size).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                row.forEach { RatingButton(it, intervals.getValue(it), enabled, onRate, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RatingButton(
    rating: Rating,
    interval: Interval,
    enabled: Boolean,
    onRate: (Rating) -> Unit,
    modifier: Modifier,
) {
    val label = stringResource(rating.label)
    val description = stringResource(R.string.rating_description, label, interval.description())
    FilledTonalButton(
        onClick = { onRate(rating) },
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = Spacing.xs, vertical = Spacing.s),
        modifier = modifier.heightIn(min = 56.dp).semantics { contentDescription = description },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            Text(interval.shortText(), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
}

@get:StringRes
private val Rating.label: Int
    get() =
        when (this) {
            Rating.AGAIN -> R.string.rating_again
            Rating.HARD -> R.string.rating_hard
            Rating.GOOD -> R.string.rating_good
            Rating.EASY -> R.string.rating_easy
        }
