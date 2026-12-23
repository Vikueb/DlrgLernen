package de.vikueb.dlrglernen.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.GeminiTerms
import de.vikueb.dlrglernen.domain.model.SourceLink
import de.vikueb.dlrglernen.ui.theme.Spacing

private val TERMS = SourceLink(GeminiTerms.URL)

/**
 * The required confirmation of Google's Gemini API terms: a checkbox labelled by its text (the whole row toggles, at
 * least 48 dp high) and, separately focusable, the link to the terms.
 */
@Composable
fun GeminiTermsCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth()) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(vertical = Spacing.s),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(stringResource(R.string.gemini_consent), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
    SourceLinkButton(TERMS, label = R.string.gemini_terms_link, description = R.string.gemini_terms_link_description)
}

/**
 * Asks once before Gemini is used with a key that was stored without the confirmation (e.g. before it existed);
 * [onConfirm] records it.
 */
@Composable
fun GeminiTermsCard(
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var checked by rememberSaveable { mutableStateOf(false) }
    var missing by rememberSaveable { mutableStateOf(false) }
    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(
                stringResource(R.string.gemini_consent_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            GeminiTermsCheckbox(checked, {
                checked = it
                missing = false
            })
            // Always enabled (a greyed-out button does not say why); without the tick it says what is missing.
            if (missing) {
                Text(
                    stringResource(R.string.gemini_consent_missing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Button(onClick = { if (checked) onConfirm() else missing = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.gemini_consent_confirm))
            }
        }
    }
}
