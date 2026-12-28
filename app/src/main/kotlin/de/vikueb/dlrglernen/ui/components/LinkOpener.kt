package de.vikueb.dlrglernen.ui.components

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R

/** Opens a checked URL in the browser; without a browser, a toast says so. */
@Composable
fun rememberLinkOpener(): (String) -> Unit {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val noBrowser = stringResource(R.string.source_link_no_browser)
    return remember(uriHandler, context, noBrowser) {
        { url ->
            // AndroidUriHandler wraps ActivityNotFoundException in an IllegalArgumentException.
            val opened =
                try {
                    uriHandler.openUri(url)
                    true
                } catch (_: IllegalArgumentException) {
                    false
                } catch (_: ActivityNotFoundException) {
                    false
                }
            if (!opened) Toast.makeText(context, noBrowser, Toast.LENGTH_LONG).show()
        }
    }
}
