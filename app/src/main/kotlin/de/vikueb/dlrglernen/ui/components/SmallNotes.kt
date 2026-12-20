package de.vikueb.dlrglernen.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.theme.Spacing

/** "Quelle: …", not clickable (untrusted plain text). */
@Composable
fun SourceReference(
    source: String,
    modifier: Modifier = Modifier,
) = Text(
    stringResource(R.string.source_reference, source),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier,
)

/** The short medical disclaimer. */
@Composable
fun Disclaimer(modifier: Modifier = Modifier) = IconNote(R.drawable.ic_info, stringResource(R.string.disclaimer), modifier)

/** A small line of secondary text after a decorative icon. */
@Composable
fun IconNote(
    @DrawableRes icon: Int,
    text: String,
    modifier: Modifier = Modifier,
) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
    Icon(
        painterResource(icon),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
    )
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
