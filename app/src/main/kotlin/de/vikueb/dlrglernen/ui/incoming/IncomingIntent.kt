package de.vikueb.dlrglernen.ui.incoming

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import de.vikueb.dlrglernen.ui.importing.CONTENT_SCHEME

/** What an intent that started or reached the app asks it to open. */
sealed interface IncomingIntent {
    /** No file, e.g. the launcher. */
    data object None : IncomingIntent

    /** „Öffnen mit“ or „Teilen“ of one file at [uri], always `content://`; untrusted. */
    data class File(
        val uri: String,
    ) : IncomingIntent

    /** „Öffnen mit“ or „Teilen“ without a usable file: no `content://` URI, several files or none. */
    data object Rejected : IncomingIntent
}

/**
 * The file an `ACTION_VIEW` (its data) or `ACTION_SEND` (`EXTRA_STREAM`, or the first `ClipData` item some apps send
 * instead) carries. Only `content://` is accepted; the MIME type and name are not looked at.
 */
fun incomingFile(intent: Intent?): IncomingIntent {
    val uri =
        when (intent?.action) {
            Intent.ACTION_VIEW -> {
                intent.data
            }

            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.uri
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                return IncomingIntent.Rejected
            }

            else -> {
                return IncomingIntent.None
            }
        }
    return if (uri?.scheme == CONTENT_SCHEME) IncomingIntent.File(uri.toString()) else IncomingIntent.Rejected
}
