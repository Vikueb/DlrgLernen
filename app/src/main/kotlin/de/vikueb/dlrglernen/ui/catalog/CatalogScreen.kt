package de.vikueb.dlrglernen.ui.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.format.label
import de.vikueb.dlrglernen.ui.theme.Spacing

/** „Decks entdecken“: the decks shipped with the app, each to add to the deck list (F.20). */
@Composable
fun CatalogScreen(
    state: CatalogUiState,
    actions: CatalogActions,
    onBack: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    (state as? CatalogUiState.Content)?.message?.let { message ->
        val text =
            when (message) {
                is CatalogMessage.Added -> stringResource(R.string.catalog_added_message, message.title)
                CatalogMessage.BlockedByOwnDeck -> stringResource(R.string.catalog_blocked)
                CatalogMessage.Failed -> stringResource(R.string.catalog_add_failed)
            }
        LaunchedEffect(message) {
            actions.messageShown()
            snackbar.showSnackbar(text)
        }
    }
    Scaffold(
        topBar = { BackTopAppBar(stringResource(R.string.catalog_title), onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (state) {
            CatalogUiState.Loading -> {
                LoadingState(stringResource(R.string.catalog_loading), modifier)
            }

            CatalogUiState.LoadFailed -> {
                ErrorState(
                    stringResource(R.string.catalog_load_failed),
                    modifier,
                    action = StateAction(stringResource(R.string.retry), actions::retry),
                )
            }

            is CatalogUiState.Content -> {
                LazyColumn(
                    modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = Spacing.l),
                    verticalArrangement = Arrangement.spacedBy(Spacing.m),
                ) {
                    item {
                        Text(
                            stringResource(R.string.catalog_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.contentWidth().padding(horizontal = Spacing.l),
                        )
                    }
                    items(state.items, key = { it.deck.id.value }) { item ->
                        CatalogEntry(item, adding = state.adding == item.deck.id, actions::add)
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogEntry(
    item: CatalogItem,
    adding: Boolean,
    onAdd: (DeckId) -> Unit,
) = ElevatedCard(
    Modifier.contentWidth().padding(horizontal = Spacing.l),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
) {
    val deck = item.deck
    Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(deck.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        val category = stringResource(deck.category.label)
        Text(
            if (deck.multipleChoice > 0) {
                stringResource(R.string.catalog_counts_mc, category, deck.cards, deck.multipleChoice)
            } else {
                stringResource(R.string.catalog_counts, category, deck.cards)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (deck.description.isNotBlank()) Text(deck.description, style = MaterialTheme.typography.bodyMedium)
        if (item.added) {
            // A state, not a disabled button: readable (contrast) and announced with the deck.
            val description = stringResource(R.string.catalog_added_description, deck.title)
            Row(
                Modifier.heightIn(min = 48.dp).semantics(mergeDescendants = true) { contentDescription = description },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.catalog_added), style = MaterialTheme.typography.labelLarge)
            }
        } else {
            val description = stringResource(R.string.catalog_add_description, deck.title)
            FilledTonalButton(
                onClick = { onAdd(deck.id) },
                enabled = !adding,
                modifier = Modifier.semantics { contentDescription = description },
            ) { Text(stringResource(R.string.catalog_add)) }
        }
    }
}
