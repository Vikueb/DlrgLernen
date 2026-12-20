package de.vikueb.dlrglernen.ui.components

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.SourceLink
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * Opens a validated [SourceLink] in the browser. Only the host is shown, as plain text, so the reader sees where the
 * link leads; the URL itself was checked by the domain (https, host, no user info) and is never rendered.
 */
@Composable
fun SourceLinkButton(
    link: SourceLink,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val description = stringResource(R.string.source_link_description, link.host)
    val noBrowser = stringResource(R.string.source_link_no_browser)
    TextButton(
        onClick = {
            // AndroidUriHandler wraps ActivityNotFoundException in an IllegalArgumentException.
            val opened =
                try {
                    uriHandler.openUri(link.url)
                    true
                } catch (_: IllegalArgumentException) {
                    false
                } catch (_: ActivityNotFoundException) {
                    false
                }
            if (!opened) Toast.makeText(context, noBrowser, Toast.LENGTH_LONG).show()
        },
        // Text colour of the surrounding banner (primary would clash with its container); icon aligned with the text.
        colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current),
        contentPadding = PaddingValues(end = Spacing.m),
        modifier = modifier.heightIn(min = 48.dp).semantics { contentDescription = description },
    ) {
        Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(Spacing.s))
        Text(stringResource(R.string.source_link, link.host))
    }
}
