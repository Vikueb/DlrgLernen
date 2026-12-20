package de.vikueb.dlrglernen.ui.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.ui.browser.CardBrowserUiState.Content
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.EmptyState
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.format.shortText
import de.vikueb.dlrglernen.ui.theme.Spacing

@Composable
fun CardBrowserScreen(
    state: CardBrowserUiState,
    query: String,
    actions: CardBrowserActions,
    onOpen: (CardId) -> Unit,
    onBack: () -> Unit,
) = Scaffold(
    topBar = { BackTopAppBar(stringResource(R.string.browser_title), onBack, subtitle = (state as? Content)?.deckTitle) },
) { padding ->
    val modifier = Modifier.padding(padding)
    val back = StateAction(stringResource(R.string.navigate_back), onBack)
    when (state) {
        CardBrowserUiState.Loading -> {
            LoadingState(stringResource(R.string.browser_loading), modifier)
        }

        CardBrowserUiState.NotFound -> {
            ErrorState(stringResource(R.string.study_not_found), modifier, action = back)
        }

        CardBrowserUiState.LoadFailed -> {
            ErrorState(
                stringResource(R.string.browser_load_failed),
                modifier,
                action = StateAction(stringResource(R.string.retry), actions::retry),
            )
        }

        is Content -> {
            if (state.totalCards == 0) {
                EmptyState(stringResource(R.string.browser_empty_title), stringResource(R.string.browser_empty_body), modifier)
            } else {
                Browser(state, query, actions, onOpen, modifier)
            }
        }
    }
}

@Composable
private fun Browser(
    state: Content,
    query: String,
    actions: CardBrowserActions,
    onOpen: (CardId) -> Unit,
    modifier: Modifier,
) = Column(modifier.fillMaxSize()) {
    Column(Modifier.contentWidth()) {
        SearchField(query, actions::search, Modifier.padding(horizontal = Spacing.l))
        FilterChips(state, actions)
    }
    if (state.cards.isEmpty()) {
        EmptyState(
            stringResource(R.string.browser_no_matches_title),
            stringResource(R.string.browser_no_matches_body),
            icon = R.drawable.ic_search,
            action = StateAction(stringResource(R.string.browser_reset_filters), actions::resetFilters),
        )
    } else {
        Text(
            pluralStringResource(R.plurals.browser_count, state.cards.size, state.cards.size),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier
                    .contentWidth()
                    .padding(horizontal = Spacing.l, vertical = Spacing.xs)
                    .semantics { liveRegion = LiveRegionMode.Polite },
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.l)) {
            items(state.cards, key = { it.id.value }) { row -> CardListItem(row, onOpen, Modifier.contentWidth()) }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onSearch: (String) -> Unit,
    modifier: Modifier,
) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onSearch,
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.browser_search_hint)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onSearch("") }) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.browser_search_clear))
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
    )
}

@Composable
private fun FilterChips(
    state: Content,
    actions: CardBrowserActions,
) = Row(
    Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = Spacing.l),
    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
) {
    FilterChip(
        selected = state.filter.flaggedOnly,
        onClick = actions::toggleFlagged,
        label = { Text(stringResource(R.string.browser_filter_flagged)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_filter_flag), contentDescription = null) },
    )
    state.tags.forEach { tag ->
        FilterChip(selected = tag in state.filter.tags, onClick = { actions.toggleTag(tag) }, label = { Text(tag) })
    }
}

@Composable
private fun CardListItem(
    row: CardRow,
    onOpen: (CardId) -> Unit,
    modifier: Modifier,
) = ListItem(
    supportingContent = {
        val type = stringResource(if (row.multipleChoice) R.string.card_type_mc else R.string.card_type_qa)
        Text(stringResource(R.string.browser_row_supporting, type, row.status.text()))
    },
    trailingContent =
        if (row.hasChat || row.flag != null) {
            {
                // Markers only: the whole row is the touch target.
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (row.hasChat) {
                        Icon(
                            painterResource(R.drawable.ic_chat),
                            contentDescription = stringResource(R.string.chat_has_history),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    row.flag?.let { FlagIcon(it) }
                }
            }
        } else {
            null
        },
    modifier = modifier.clickable(onClickLabel = stringResource(R.string.browser_open_card), role = Role.Button) { onOpen(row.id) },
) { Text(row.question, maxLines = 3, overflow = TextOverflow.Ellipsis) }

@Composable
private fun FlagIcon(severity: ContentFlag.Severity) {
    val warning = severity == ContentFlag.Severity.WARNING
    Icon(
        painterResource(if (warning) R.drawable.ic_warning else R.drawable.ic_info),
        contentDescription = stringResource(if (warning) R.string.flag_warning else R.string.flag_info),
        tint = if (warning) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
    )
}

@Composable
private fun CardStatus.text(): String =
    when (this) {
        CardStatus.New -> stringResource(R.string.card_status_new)
        CardStatus.Due -> stringResource(R.string.card_status_due)
        is CardStatus.Scheduled -> stringResource(R.string.card_status_next, interval.shortText())
    }
