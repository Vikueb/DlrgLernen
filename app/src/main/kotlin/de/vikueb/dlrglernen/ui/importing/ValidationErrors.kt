package de.vikueb.dlrglernen.ui.importing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.format.ValidationError
import de.vikueb.dlrglernen.ui.components.contentPadding
import de.vikueb.dlrglernen.ui.theme.Spacing

/** The problems of an invalid file: where (never what) and why, at most [MAX_SHOWN], with technical details. */
@Composable
internal fun ValidationErrors(
    state: ImportUiState.Invalid,
    onChooseOther: () -> Unit,
    modifier: Modifier,
) = BoxWithConstraints(modifier.fillMaxSize()) {
    val resources = LocalResources.current
    val shown = state.errors.take(MAX_SHOWN)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(contentPadding(maxWidth), Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        item { Header(state) }
        items(shown) { error ->
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                Text(describeLocation(error.path, resources), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(error.code.text), style = MaterialTheme.typography.bodyMedium)
            }
        }
        val more = state.errors.size - shown.size
        if (more >
            0
        ) {
            item { Text(pluralStringResource(R.plurals.import_errors_more, more, more), style = MaterialTheme.typography.bodyMedium) }
        }
        item { TechnicalDetails(state.errors) }
        item { Button(onClick = onChooseOther, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.file_choose_other)) } }
    }
}

@Composable
private fun Header(state: ImportUiState.Invalid) =
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Icon(
            painterResource(R.drawable.ic_error),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(48.dp),
        )
        Text(
            stringResource(R.string.import_invalid_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            if (state.atLimit) {
                stringResource(R.string.import_invalid_body_max)
            } else {
                pluralStringResource(R.plurals.import_invalid_body, state.errors.size, state.errors.size)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
    }

/** Path and English message of every error, selectable for deck authors. */
@Composable
private fun TechnicalDetails(errors: List<ValidationError>) =
    Column {
        var expanded by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { expanded = !expanded }) {
            Icon(painterResource(if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more), contentDescription = null)
            Text(stringResource(R.string.import_details))
        }
        if (expanded) {
            SelectionContainer {
                Text(
                    errors.joinToString("\n") { "${it.path} ${it.message}" },
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
    }

private const val MAX_SHOWN = 20
