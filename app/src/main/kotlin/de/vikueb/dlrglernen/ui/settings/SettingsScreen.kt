package de.vikueb.dlrglernen.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.components.TopLevelScaffold
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.theme.Spacing

/** Placeholder until the API key settings (phase 4): what is planned, how the theme works, version and disclaimer. */
@Composable
fun SettingsScreen(versionName: String) =
    TopLevelScaffold(stringResource(R.string.nav_settings)) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .contentWidth(),
        ) {
            Section(R.string.settings_section_ai)
            Item(stringResource(R.string.settings_api_key), stringResource(R.string.coming_soon))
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
