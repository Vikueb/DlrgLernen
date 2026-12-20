package de.vikueb.dlrglernen.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * A coloured note: decorative [icon] beside an optional [title] and the [content]. The meaning is carried by icon
 * and text, never by [containerColor] alone.
 */
@Composable
fun Banner(
    @DrawableRes icon: Int,
    containerColor: Color,
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Surface(
    color = containerColor,
    contentColor = contentColorFor(containerColor),
    shape = MaterialTheme.shapes.medium,
    modifier = modifier.fillMaxWidth(),
) {
    Row(Modifier.padding(Spacing.m), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Icon(painterResource(icon), contentDescription = null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            title?.let { Text(it, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() }) }
            content()
        }
    }
}
