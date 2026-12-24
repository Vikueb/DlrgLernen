package de.vikueb.dlrglernen.ui.decks

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.ui.components.ProgressBar
import de.vikueb.dlrglernen.ui.format.text
import de.vikueb.dlrglernen.ui.theme.Spacing

/** The actions of a deck's overflow menu. */
interface DeckMenu {
    /** Opens a management dialog (own decks only). */
    fun open(opened: DeckDialog)

    /** Exports the deck as a file (any deck). */
    fun export(deck: DeckItem)

    /** Whether a document is being added just now; no second one starts meanwhile. */
    val addingDocument: Boolean get() = false

    /** Picks a document to keep for the deck's chat (any deck). */
    fun addDocument(deck: DeckItem)

    /** Lists the deck's documents to remove one (any deck). */
    fun openDocuments(deck: DeckItem)
}

/**
 * A deck with today's counts and progress; only its buttons are clickable: „Lernen“ ([onStudy]), or „Trotzdem üben“
 * ([onPractice]) once nothing is left for today, and „Lernoptionen“ ([onOptions]: filter, practice, exam) for a deck
 * with cards. The buttons wrap with large fonts. [onBrowse] null hides "Karten". The
 * overflow menu ([menu]) offers the export and the documents („Unterlagen“) for every deck; renaming, the category and deleting only for the user's own
 * decks (bundled decks come from the app).
 */
@Composable
fun DeckCard(
    deck: DeckItem,
    onStudy: () -> Unit,
    onPractice: () -> Unit,
    onOptions: () -> Unit,
    onBrowse: (() -> Unit)?,
    modifier: Modifier = Modifier,
    menu: DeckMenu? = null,
) = ElevatedCard(
    modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    // The DLRG surface container instead of the M3 default (which is tinted bluish in the dark theme).
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
) {
    Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Row {
            // One heading for TalkBack: origin and title are read together. The category is the section heading above.
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { heading() },
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                // Imported decks must not pass as the shipped ones.
                if (deck.origin == Deck.Origin.USER) {
                    Text(
                        stringResource(R.string.deck_origin_user),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(deck.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (menu != null) OverflowMenu(deck, menu)
        }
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
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.End)) {
            onBrowse?.let {
                TextButton(onClick = it, Modifier.readAs(deck.action(R.string.deck_browse)), enabled = deck.cardCount > 0) {
                    Text(stringResource(R.string.deck_browse))
                }
            }
            if (deck.cardCount > 0) {
                TextButton(
                    onClick = onOptions,
                    Modifier.readAs(deck.action(R.string.deck_options)),
                ) { Text(stringResource(R.string.deck_options)) }
            }
            if (deck.canStudy || deck.cardCount == 0) {
                Button(onClick = onStudy, Modifier.readAs(deck.action(R.string.deck_study)), enabled = deck.canStudy) {
                    Text(stringResource(R.string.deck_study))
                }
            } else {
                FilledTonalButton(
                    onClick = onPractice,
                    Modifier.readAs(deck.action(R.string.deck_practice)),
                ) { Text(stringResource(R.string.deck_practice)) }
            }
        }
    }
}

@Composable
private fun OverflowMenu(
    deck: DeckItem,
    menu: DeckMenu,
) = Box {
    var expanded by remember { mutableStateOf(false) }
    IconButton(onClick = { expanded = true }) {
        Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.deck_more_options, deck.title))
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        fun item(dialog: DeckDialog) {
            expanded = false
            menu.open(dialog)
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.deck_export)) },
            onClick = {
                expanded = false
                menu.export(deck)
            },
            leadingIcon = { Icon(painterResource(R.drawable.ic_download), contentDescription = null) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.deck_add_document)) },
            enabled = !menu.addingDocument,
            onClick = {
                expanded = false
                menu.addDocument(deck)
            },
            leadingIcon = { Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.deck_remove_document)) },
            onClick = {
                expanded = false
                menu.openDocuments(deck)
            },
        )
        // Title and category of a bundled deck come from its file (the sync would overwrite them); removing it is fine.
        if (deck.origin == Deck.Origin.USER) {
            DropdownMenuItem(text = { Text(stringResource(R.string.deck_rename)) }, onClick = { item(DeckDialog.Rename(deck)) })
            DropdownMenuItem(text = { Text(stringResource(R.string.deck_change_category)) }, onClick = { item(DeckDialog.Category(deck)) })
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.deck_delete), color = MaterialTheme.colorScheme.error) },
            onClick = { item(DeckDialog.Delete(deck)) },
        )
    }
}

/**
 * A button read with its deck ("Lernen: San A"): every deck has the same buttons. The visible label comes first, so
 * Voice Access still finds it.
 */
@Composable
private fun DeckItem.action(
    @StringRes label: Int,
) = stringResource(R.string.deck_action, stringResource(label), title)

private fun Modifier.readAs(description: String) = semantics { contentDescription = description }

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
