package de.vikueb.dlrglernen.ui.decks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.Disclaimer
import de.vikueb.dlrglernen.ui.components.EmptyState
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.TopLevelScaffold
import de.vikueb.dlrglernen.ui.components.contentPadding
import de.vikueb.dlrglernen.ui.theme.Spacing

@Composable
fun DecksScreen(
    state: DecksUiState,
    onStudy: (DeckId) -> Unit,
    onBrowse: ((DeckId) -> Unit)?,
    onAcknowledgeKeyLoss: () -> Unit,
    onRetry: () -> Unit,
    onOpenApiKey: () -> Unit,
) = TopLevelScaffold(stringResource(R.string.app_name)) { padding ->
    val modifier = Modifier.padding(padding)
    when (state) {
        DecksUiState.SettingUp -> {
            LoadingState(stringResource(R.string.decks_setting_up), modifier)
        }

        DecksUiState.Failed -> {
            ErrorState(
                stringResource(R.string.decks_sync_failed_title),
                modifier,
                body = stringResource(R.string.decks_sync_failed_body),
            )
        }

        DecksUiState.LoadFailed -> {
            ErrorState(
                stringResource(R.string.decks_load_failed_title),
                modifier,
                body = stringResource(R.string.decks_load_failed_body),
                action = StateAction(stringResource(R.string.retry), onRetry),
            )
        }

        DecksUiState.Empty -> {
            EmptyState(stringResource(R.string.decks_empty_title), stringResource(R.string.decks_empty_body), modifier)
        }

        is DecksUiState.Content -> {
            DeckList(state, onStudy, onBrowse, KeyLossActions(onAcknowledgeKeyLoss, onOpenApiKey), modifier)
        }
    }
}

@Composable
private fun DeckList(
    state: DecksUiState.Content,
    onStudy: (DeckId) -> Unit,
    onBrowse: ((DeckId) -> Unit)?,
    keyLoss: KeyLossActions,
    modifier: Modifier,
) = Column(modifier.fillMaxSize()) {
    if (state.syncing) {
        val syncing = stringResource(R.string.decks_syncing)
        LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = syncing })
    }
    // Full width, so the list also scrolls beside the centred cards on wide screens.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        DeckItems(state, onStudy, onBrowse, keyLoss, PaddingValues(contentPadding(maxWidth), Spacing.l))
    }
}

@Composable
private fun DeckItems(
    state: DecksUiState.Content,
    onStudy: (DeckId) -> Unit,
    onBrowse: ((DeckId) -> Unit)?,
    keyLoss: KeyLossActions,
    padding: PaddingValues,
) = LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = padding,
    verticalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    if (state.keyLosses.isNotEmpty()) item { KeyLossBanner(state.keyLosses, keyLoss) }
    if (state.syncPartiallyFailed) item { SyncPartialBanner() }
    items(state.decks, key = { it.id.value }) { deck ->
        DeckCard(deck, onStudy = { onStudy(deck.id) }, onBrowse = onBrowse?.let { { it(deck.id) } })
    }
    item { Disclaimer(Modifier.padding(vertical = Spacing.s)) }
}

@Composable
private fun KeyLossBanner(
    losses: Set<KeyLoss>,
    actions: KeyLossActions,
) = Banner(
    icon = R.drawable.ic_warning,
    containerColor = MaterialTheme.colorScheme.errorContainer,
    title = stringResource(R.string.key_loss_title),
) {
    if (KeyLoss.DATABASE in losses) Text(stringResource(R.string.key_loss_database), style = MaterialTheme.typography.bodyMedium)
    if (KeyLoss.KEYSET in losses) Text(stringResource(R.string.key_loss_keyset), style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.align(Alignment.End)) {
        if (KeyLoss.KEYSET in losses) TextButton(onClick = actions.openApiKey) { Text(stringResource(R.string.key_loss_to_settings)) }
        TextButton(onClick = actions.acknowledge) { Text(stringResource(R.string.key_loss_ack)) }
    }
}

@Composable
private fun SyncPartialBanner() =
    Banner(icon = R.drawable.ic_error, containerColor = MaterialTheme.colorScheme.errorContainer) {
        Text(stringResource(R.string.decks_sync_partial), style = MaterialTheme.typography.bodyMedium)
    }

private class KeyLossActions(
    val acknowledge: () -> Unit,
    val openApiKey: () -> Unit,
)
