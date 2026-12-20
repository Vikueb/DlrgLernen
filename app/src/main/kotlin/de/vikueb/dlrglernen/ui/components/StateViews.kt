package de.vikueb.dlrglernen.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.theme.Spacing

/** A button for an empty or error state. */
data class StateAction(
    val label: String,
    val onClick: () -> Unit,
)

@Composable
fun LoadingState(
    text: String,
    modifier: Modifier = Modifier,
) = CenteredState(modifier) {
    CircularProgressIndicator()
    Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}

@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_cards,
    action: StateAction? = null,
) = MessageState(icon, MaterialTheme.colorScheme.onSurfaceVariant, title, body, action, modifier)

@Composable
fun ErrorState(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    action: StateAction? = null,
) = MessageState(
    R.drawable.ic_error,
    MaterialTheme.colorScheme.error,
    title,
    body,
    action,
    modifier.semantics { liveRegion = LiveRegionMode.Polite },
)

@Composable
private fun MessageState(
    @DrawableRes icon: Int,
    iconTint: Color,
    title: String,
    body: String?,
    action: StateAction?,
    modifier: Modifier,
) = CenteredState(modifier) {
    Icon(painterResource(icon), contentDescription = null, tint = iconTint, modifier = Modifier.size(48.dp))
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
    body?.let { Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
    action?.let { Button(onClick = it.onClick) { Text(it.label) } }
}

/** A scrollable column centred on the screen, for state messages and the end of a session. */
@Composable
fun CenteredState(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier =
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .contentWidth()
            .padding(Spacing.xl),
    verticalArrangement = Arrangement.spacedBy(Spacing.m, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
    content = content,
)
