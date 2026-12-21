package de.vikueb.dlrglernen.ui.decks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.components.ProgressBar
import de.vikueb.dlrglernen.ui.format.label
import de.vikueb.dlrglernen.ui.format.text
import de.vikueb.dlrglernen.ui.theme.Spacing

/** A deck with today's counts and progress; only its buttons are clickable. [onBrowse] null hides "Karten". */
@Composable
fun DeckCard(
    deck: DeckItem,
    onStudy: () -> Unit,
    onBrowse: (() -> Unit)?,
    modifier: Modifier = Modifier,
) = ElevatedCard(
    modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    // The DLRG surface container instead of the M3 default (which is tinted bluish in the dark theme).
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
) {
    Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(stringResource(deck.category.label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            deck.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        if (deck.description.isNotBlank()) {
            Text(
                deck.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (deck.cardCount == 0) {
            Text(stringResource(R.string.deck_no_cards), style = MaterialTheme.typography.bodyMedium)
        } else {
            StatusLine(deck)
            ProgressBar(deck.seen.toFloat() / deck.cardCount, Modifier.fillMaxWidth())
            Text(
                pluralStringResource(R.plurals.deck_progress, deck.cardCount, deck.seen, deck.cardCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.End)) {
            onBrowse?.let { TextButton(onClick = it, enabled = deck.cardCount > 0) { Text(stringResource(R.string.deck_browse)) } }
            Button(onClick = onStudy, enabled = deck.canStudy) { Text(stringResource(R.string.deck_study)) }
        }
    }
}

@Composable
private fun StatusLine(deck: DeckItem) =
    Text(
        if (deck.canStudy) {
            stringResource(R.string.deck_due_new, deck.due, deck.new)
        } else {
            stringResource(R.string.deck_done_today) + "\n" + deck.nextDue.text()
        },
        style = MaterialTheme.typography.bodyMedium,
    )
