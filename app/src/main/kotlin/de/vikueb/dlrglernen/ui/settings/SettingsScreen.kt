package de.vikueb.dlrglernen.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.ui.components.ConfirmDeleteDialog
import de.vikueb.dlrglernen.ui.components.TopLevelScaffold
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.theme.Spacing
import kotlinx.coroutines.launch

/** The settings overview: API key status, model choice, deleting all chats, theme, version and disclaimer. */
@Composable
fun SettingsScreen(
    versionName: String,
    state: SettingsUiState,
    actions: SettingsActions,
    onOpenApiKey: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    state.notice?.let { notice ->
        val text = stringResource(if (notice == SettingsNotice.CHATS_DELETED) R.string.chats_deleted_all else R.string.chats_delete_failed)
        LaunchedEffect(notice) {
            scope.launch { snackbar.showSnackbar(text) }
            actions.noticeShown()
        }
    }
    TopLevelScaffold(stringResource(R.string.nav_settings), snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .contentWidth(),
        ) {
            Section(R.string.settings_section_ai)
            ApiKeyItem(state.keySuffix, onOpenApiKey)
            ModelChoice(state.model, actions::selectModel)
            DeleteAllChatsItem(state.chatCount, actions::deleteAllChats)
            Section(R.string.settings_section_appearance)
            Item(stringResource(R.string.settings_theme), stringResource(R.string.settings_theme_system))
            Section(R.string.settings_section_about)
            Item(stringResource(R.string.settings_version), versionName)
            Text(
                stringResource(R.string.disclaimer_long),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
            )
        }
    }
}

@Composable
private fun ApiKeyItem(
    keySuffix: String?,
    onOpen: () -> Unit,
) = ListItem(
    supportingContent = {
        Text(
            keySuffix?.let { stringResource(R.string.settings_api_key_stored, stringResource(R.string.api_key_masked, it)) }
                ?: stringResource(R.string.settings_api_key_none),
        )
    },
    trailingContent = { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null) },
    modifier = Modifier.clickable(role = Role.Button, onClick = onOpen),
) { Text(stringResource(R.string.settings_api_key)) }

@Composable
private fun ModelChoice(
    selected: AiModelChoice,
    onSelect: (AiModelChoice) -> Unit,
) {
    Text(
        stringResource(R.string.settings_model_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.m).semantics { heading() },
    )
    Column(Modifier.selectableGroup()) {
        AiModelChoice.entries.forEach { choice ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .selectable(selected = choice == selected, role = Role.RadioButton) { onSelect(choice) }
                    .padding(horizontal = Spacing.l, vertical = Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                RadioButton(selected = choice == selected, onClick = null)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(choice.title), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(choice.description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeleteAllChatsItem(
    chatCount: Int,
    onDelete: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val enabled = chatCount > 0
    val disabled = MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA)
    ListItem(
        supportingContent = {
            Text(
                if (enabled) {
                    pluralStringResource(
                        R.plurals.settings_chats_count,
                        chatCount,
                        chatCount,
                    )
                } else {
                    stringResource(R.string.settings_chats_none)
                },
            )
        },
        colors =
            if (enabled) {
                ListItemDefaults.colors()
            } else {
                ListItemDefaults.colors(headlineColor = disabled, supportingColor = disabled)
            },
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button) { confirming = true },
    ) { Text(stringResource(R.string.settings_chats_delete_all)) }
    if (confirming) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.chats_delete_all_title),
            body = stringResource(R.string.chats_delete_all_body),
            confirm = stringResource(R.string.chats_delete_all_confirm),
            onConfirm = onDelete,
            onDismiss = { confirming = false },
        )
    }
}

@Composable
private fun Section(
    @StringRes title: Int,
) = Text(
    stringResource(title),
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.xl, bottom = Spacing.xs).semantics { heading() },
)

@Composable
private fun Item(
    headline: String,
    supporting: String,
) = ListItem(
    supportingContent = { Text(supporting) },
    modifier = Modifier.semantics(mergeDescendants = true) {},
) { Text(headline) }

private const val DISABLED_ALPHA = 0.38f
