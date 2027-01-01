package de.vikueb.dlrglernen.ui.update

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.theme.Spacing

private val HIGHLIGHT_WIDTH = 3.dp

// Simplified drawings of GitHub and Android, which look different on every phone; what to tap has a thick frame.
// They only repeat the step's text, so accessibility services skip them.

@Composable
internal fun ReleasePageIllustration() =
    Illustration {
        Entry(stringResource(R.string.update_picture_address), R.drawable.ic_search)
        Text(stringResource(R.string.update_picture_release), style = MaterialTheme.typography.titleMedium)
    }

@Composable
internal fun AssetsIllustration() =
    Illustration {
        Text(stringResource(R.string.update_picture_assets), style = MaterialTheme.typography.titleSmall)
        Entry(stringResource(R.string.update_picture_apk), R.drawable.ic_download, highlighted = true)
        Entry(stringResource(R.string.update_picture_checksum), R.drawable.ic_description)
        Entry(stringResource(R.string.update_picture_zip), R.drawable.ic_description)
    }

@Composable
internal fun DownloadedIllustration() =
    Illustration {
        Entry(
            stringResource(R.string.update_picture_downloaded),
            R.drawable.ic_download,
            highlighted = true,
            supporting = stringResource(R.string.update_picture_apk),
        )
    }

@Composable
internal fun AllowSourceIllustration(allowed: Boolean) =
    Illustration {
        Text(stringResource(R.string.update_picture_unknown_apps), style = MaterialTheme.typography.titleSmall)
        Entry(stringResource(R.string.update_picture_trust), highlighted = true) { Switch(checked = allowed, onCheckedChange = null) }
    }

@Composable
internal fun InstallIllustration() =
    Illustration {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.update_picture_question), style = MaterialTheme.typography.bodyMedium)
        Entry(stringResource(R.string.update_offer_open), highlighted = true)
    }

@Composable
private fun Illustration(content: @Composable ColumnScope.() -> Unit) =
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
    ) {
        Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s), content = content)
    }

@Composable
private fun Entry(
    text: String,
    @DrawableRes icon: Int? = null,
    highlighted: Boolean = false,
    supporting: String? = null,
    trailing: @Composable () -> Unit = {},
) = Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = MaterialTheme.shapes.medium,
    border = if (highlighted) BorderStroke(HIGHLIGHT_WIDTH, MaterialTheme.colorScheme.primary) else null,
    modifier = Modifier.fillMaxWidth(),
) {
    Row(
        Modifier.padding(Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        icon?.let { Icon(painterResource(it), contentDescription = null) }
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            supporting?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
        trailing()
    }
}
